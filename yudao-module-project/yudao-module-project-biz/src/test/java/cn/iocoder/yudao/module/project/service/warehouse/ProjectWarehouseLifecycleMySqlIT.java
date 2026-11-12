package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.material.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;

import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@Import({ProjectWarehouseServiceImpl.class, ProjectWarehouseLifecycleService.class, ProjectStockBalanceServiceImpl.class,
        ProjectStockBatchPostingServiceImpl.class, ProjectUnifiedStockService.class,
        ProjectWarehouseLifecycleMySqlSupport.Config.class, JacksonAutoConfiguration.class})
@MapperScan(basePackageClasses={ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectPurchaseInboundMapper.class})
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13337/ph2_035_lifecycle?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements="SELECT 1",executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectWarehouseLifecycleMySqlIT extends ProjectWarehouseLifecycleMySqlSupport {
    @ParameterizedTest @ValueSource(strings={"requisition-build","requisition-stock","purchase","inbound","outbound"})
    void everyDocumentEntryLocksSortedUniqueWarehouseIdsWithoutReorderingItems(String kind) throws Exception {
        long second=WAREHOUSE+10;
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(?,?,'第二仓',0,?)",second,CODE+"_2",TENANT);
        String serviceName,itemName,method;
        switch(kind) {
            case "requisition-build": serviceName="material.ProjectMaterialRequisitionServiceImpl";
                itemName="controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO$Item";method="buildItemList";break;
            case "requisition-stock": serviceName="material.ProjectMaterialRequisitionStockService";
                itemName="dal.dataobject.material.ProjectMaterialRequisitionItemDO";method="validateWarehouses";break;
            case "purchase": serviceName="purchase.ProjectPurchaseInboundService";
                itemName="dal.dataobject.purchase.ProjectPurchaseInboundItemDO";method="validateWarehouses";break;
            case "inbound": serviceName="material.ProjectProductInboundServiceImpl";
                itemName="dal.dataobject.material.ProjectProductInboundItemDO";method="validateItemWarehouses";break;
            default: serviceName="material.ProjectProductOutboundServiceImpl";
                itemName="dal.dataobject.material.ProjectProductOutboundItemDO";method="validateItemWarehouses";
        }
        String prefix="cn.iocoder.yudao.module.project.";
        Object service=Class.forName(prefix+"service."+serviceName).newInstance();
        org.springframework.test.util.ReflectionTestUtils.setField(service,"warehouseService",warehouses);
        if("requisition-build".equals(kind)) org.springframework.test.util.ReflectionTestUtils.setField(service,"projectMaterialMapper",materialMapper);
        List<Object> items=new ArrayList<>();
        for(Long id:Arrays.asList(second,WAREHOUSE,second)) {
            Object item=Class.forName(prefix+itemName).newInstance();
            org.springframework.test.util.ReflectionTestUtils.invokeSetterMethod(item,"setWarehouseId",id);
            org.springframework.test.util.ReflectionTestUtils.invokeSetterMethod(item,"setMaterialId",MATERIAL);
            org.springframework.test.util.ReflectionTestUtils.invokeSetterMethod(item,"setQty",java.math.BigDecimal.ONE);
            if(!"requisition-build".equals(kind)) org.springframework.test.util.ReflectionTestUtils.invokeSetterMethod(item,"setWarehouseCode",id==second?CODE+"_2":CODE);
            items.add(item);
        }
        tx(()->{
            Object result;
            if("requisition-build".equals(kind)) result=org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,method,1L,items);
            else if("purchase".equals(kind)) result=org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,method,items,"历史冲销",null);
            else result=org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,method,items,"历史冲销");
            if(result instanceof List) {
                List<Long> ids=new ArrayList<>();
                for(Object row:(List<?>)result) ids.add((Long)org.springframework.test.util.ReflectionTestUtils.invokeGetterMethod(row,"getWarehouseId"));
                assertEquals(Arrays.asList(second,WAREHOUSE,second),ids);
            }
        });
        assertEquals(Arrays.asList(WAREHOUSE,second),trace.sharedWarehouseIds,"真实SQL应只按仓ID升序锁一次，不能改业务明细顺序");
        assertEquals(second,((Long)org.springframework.test.util.ReflectionTestUtils.invokeGetterMethod(items.get(0),"getWarehouseId")).longValue());
    }
    @ParameterizedTest @ValueSource(strings={"purchase_inbound","product_inbound","material_requisition"})
    void invisibleUnfinishedDocumentStillBlocksOnlyItsTenantWarehouse(String kind) {
        document(kind,1,"draft",TENANT,TENANT,WAREHOUSE,false,false);
        LoginUser user=new LoginUser().setId(993537L).setTenantId(TENANT).setVisitTenantId(TENANT).setUserType(UserTypeEnum.ADMIN.getValue());
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(user,null,Collections.emptyList()));
        try(org.apache.ibatis.session.SqlSession session=sqlSessionFactory.openSession()) {
            Object hidden="purchase_inbound".equals(kind)?session.getMapper(ProjectPurchaseInboundMapper.class).selectById(1L)
                    :"product_inbound".equals(kind)?session.getMapper(ProjectProductInboundMapper.class).selectById(1L)
                    :session.getMapper(ProjectMaterialRequisitionMapper.class).selectById(1L);
            assertNull(hidden,"真实数据权限拦截器必须隐藏无权限单据");
        }
        rejected("尚未处理完");
        jdbc.update("UPDATE project_"+kind+" SET tenant_id=? WHERE id=1",OTHER);
        jdbc.update("UPDATE project_"+kind+"_item SET tenant_id=? WHERE tenant_id=?",OTHER,TENANT);
        lifecycle.updateStatus(WAREHOUSE,1);assertEquals(1,status());
    }

    @Test void oppositeInputOrdersAndTwoQueuedStopsDoNotCreateFourTransactionDeadlock() throws Exception {
        long second=WAREHOUSE+10;
        String secondCode=CODE+"_2";
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(?,?,'第二仓',0,?)",second,secondCode,TENANT);
        balance(MATERIAL,TENANT,CODE,1,1,0,false);balance(MATERIAL,TENANT,secondCode,1,1,0,false);
        jdbc.update("UPDATE project_material SET current_stock=2,available_stock=2 WHERE id=?",MATERIAL);
        trace.multiReached=new CountDownLatch(2);trace.multiRelease=new CountDownLatch(1);
        ExecutorService executor=Executors.newFixedThreadPool(4);
        try {
            Future<?> first=worker(executor,"multi-business-A",()->multiBatch("multi-A",CODE,secondCode));
            Future<?> secondBusiness=worker(executor,"multi-business-B",()->multiBatch("multi-B",secondCode,CODE));
            await(trace.multiReached);
            Future<?> stopA=worker(executor,"multi-stop-A",()->assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,1)));
            Future<?> stopB=worker(executor,"multi-stop-B",()->assertThrows(ServiceException.class,()->lifecycle.updateStatus(second,1)));
            assertWaiting(stopA);
            try { stopB.get(250,TimeUnit.MILLISECONDS); }
            catch(TimeoutException expected) {
                assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>=2);
            }
            trace.multiRelease.countDown();
            first.get(12,TimeUnit.SECONDS);secondBusiness.get(12,TimeUnit.SECONDS);stopA.get(12,TimeUnit.SECONDS);stopB.get(12,TimeUnit.SECONDS);
            assertEquals(0,trace.deadlocks.get(),"固定仓ID顺序必须消除排队停用造成的四事务死锁，不能靠库存重试掩盖");
            assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=?",Integer.class,TENANT));
            assertEquals(0,status());assertEquals(0,jdbc.queryForObject("SELECT status FROM project_warehouse WHERE id=?",Integer.class,second));
            assertEquals(0,new java.math.BigDecimal("6").compareTo(jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=?",java.math.BigDecimal.class,MATERIAL)));
        } finally { trace.multiRelease.countDown();shutdown(executor); }
    }
    private void multiBatch(String key,String first,String second) {
        List<ProjectStockMutationDTO> mutations=new ArrayList<>();
        for(String code:Arrays.asList(first,second)) mutations.add(ProjectStockMutationDTO.builder().materialId(MATERIAL)
                .projectId(0L).warehouseCode(code).unit("件").direction("in").quantity(java.math.BigDecimal.ONE)
                .unitPrice(java.math.BigDecimal.ONE).amount(java.math.BigDecimal.ONE).idempotencyKey(key+code).build());
        batch.postBatch(ProjectStockBatchPostReqDTO.builder().requestId(key).action("POST").bizType("PH2035_LIFECYCLE").bizId(1L).mutations(mutations).build());
    }
    @Test void emptyOrAllZeroWarehouseCanDisableAndEnableIdempotently() {
        balance(MATERIAL,TENANT,CODE,0,0,0,false);
        lifecycle.updateStatus(WAREHOUSE,1);
        assertEquals(1,status());
        int before=trace.sql.size();
        lifecycle.updateStatus(WAREHOUSE,1);
        assertTrue(trace.sql.subList(before,trace.sql.size()).stream().noneMatch(s -> s.contains("update project_warehouse")));
        assertEquals(WAREHOUSE,warehouses.getWarehouse(WAREHOUSE).getId().longValue());
        assertEquals(1,warehouses.getWarehouseNavigationList().size());
        assertTrue(warehouses.getWarehouseSimpleList().isEmpty());
        assertThrows(ServiceException.class,()->warehouses.requireAvailable(WAREHOUSE,"入库保存"));
        assertThrows(ServiceException.class,()->stock.increaseStock(adjust("disabled")));
        lifecycle.updateStatus(WAREHOUSE,0);
        lifecycle.updateStatus(WAREHOUSE,0);
        assertEquals(0,status());
    }
    @ParameterizedTest @CsvSource({"1,0,0","0,1,0","0,0,1","-1,0,0","0,-1,0","0,0,-1"})
    void everyNonzeroBalanceFieldBlocksIncludingNegativeValues(String current,String available,String locked) {
        balance(MATERIAL,TENANT,CODE,current,available,locked,false);
        rejected("库存尚未清零");
    }
    @ParameterizedTest @ValueSource(strings={"current_qty","available_qty","locked_qty"})
    void nullBalanceFieldCannotMasqueradeAsZero(String field) {
        balance(MATERIAL,TENANT,CODE,0,0,0,false);
        jdbc.update("UPDATE project_stock_balance SET "+field+"=NULL WHERE tenant_id=?",TENANT);
        rejected("库存余额字段缺失");
    }
    @Test void rowsDoNotCancelAndOtherWarehouseTenantDeletedRowsDoNotBlock() {
        balance(MATERIAL,TENANT,CODE,1,1,0,false);
        balance(MATERIAL+1,TENANT,CODE,-1,-1,0,false);
        rejected("库存尚未清零");
        jdbc.update("UPDATE project_stock_balance SET deleted=1 WHERE tenant_id=?",TENANT);
        balance(MATERIAL,OTHER,CODE,9,9,9,false);
        balance(MATERIAL+2,TENANT,"OTHER_WAREHOUSE",9,9,9,false);
        lifecycle.updateStatus(WAREHOUSE,1);
        assertEquals(1,status());
    }
    @ParameterizedTest @CsvSource({"purchase_inbound,draft","purchase_inbound,partial_inbound",
            "product_inbound,draft","product_inbound,partial_inbound","material_requisition,draft",
            "material_requisition,submitted","material_requisition,processing","material_requisition,approved"})
    void unfinishedDocumentStatesBlockByRealItemWarehouse(String kind,String state) {
        document(kind,1,state,TENANT,TENANT,WAREHOUSE,false,false);
        rejected("尚未处理完");
    }
    @ParameterizedTest @CsvSource({"purchase_inbound,confirmed","purchase_inbound,reversed","purchase_inbound,voided",
            "product_inbound,confirmed","product_inbound,reversed","product_inbound,voided",
            "material_requisition,confirmed","material_requisition,rejected","material_requisition,withdrawn",
            "material_requisition,canceled","material_requisition,superseded","material_requisition,voided"})
    void finishedDocumentStatesPermitDisable(String kind,String state) {
        document(kind,1,state,TENANT,TENANT,WAREHOUSE,false,false);
        lifecycle.updateStatus(WAREHOUSE,1); assertEquals(1,status());
    }
    @ParameterizedTest @ValueSource(strings={"purchase_inbound","product_inbound","material_requisition"})
    void unknownNullOrEmptyStateFailsClosed(String kind) {
        for(String state:Arrays.asList("new_status","",null)) {
            document(kind,1,state,TENANT,TENANT,WAREHOUSE,false,false);
            rejected("状态未知");
            jdbc.update("DELETE FROM project_"+kind+"_item WHERE tenant_id=?",TENANT);
            jdbc.update("DELETE FROM project_"+kind+" WHERE tenant_id=?",TENANT);
        }
    }
    @ParameterizedTest @ValueSource(strings={"purchase_inbound","product_inbound","material_requisition"})
    void documentHeadItemTenantDeletionAndWarehouseAreAllScoped(String kind) {
        document(kind,1,"draft",OTHER,OTHER,WAREHOUSE,false,false);
        document(kind,2,"draft",OTHER,TENANT,WAREHOUSE,false,false);
        document(kind,3,"draft",TENANT,OTHER,WAREHOUSE,false,false);
        document(kind,4,"draft",TENANT,TENANT,WAREHOUSE+99,false,false);
        document(kind,5,"draft",TENANT,TENANT,WAREHOUSE,true,false);
        document(kind,6,"draft",TENANT,TENANT,WAREHOUSE,false,true);
        lifecycle.updateStatus(WAREHOUSE,1); assertEquals(1,status());
    }
    @Test void invalidInputTenantDeletedAndUnknownWarehouseStateAreRejectedWithoutMutation() {
        for(Integer target:Arrays.asList(null,-1,2)) {
            assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,target)); assertEquals(0,status());
        }
        assertThrows(ServiceException.class,()->lifecycle.updateStatus(null,1));
        assertThrows(ServiceException.class,()->lifecycle.updateStatus(0L,1));
        TenantContextHolder.setTenantId(OTHER);
        assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,1));
        TenantContextHolder.clear();
        assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,1));
        TenantContextHolder.setTenantId(TENANT);
        for(Integer current:Arrays.asList(2,null)) {
            jdbc.update("UPDATE project_warehouse SET status=? WHERE id=?",current,WAREHOUSE);
            assertTrue(assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,0)).getMessage().contains("当前状态未知"));
        }
        jdbc.update("UPDATE project_warehouse SET status=0,deleted=1 WHERE id=?",WAREHOUSE);
        assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,1)); assertEquals(0,status());
    }
    @Test void realDatabaseWriteFailureRollsBackAndHasChineseBusinessError() {
        jdbc.execute("CREATE TRIGGER ph2035_lifecycle_fail BEFORE UPDATE ON project_warehouse FOR EACH ROW "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2035 forced warehouse update failure'");
        ServiceException failure=assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,1));
        assertTrue(failure.getMessage().contains("仓库档案保存失败")); assertEquals(0,status());
    }
    @Test void outerRollbackRestoresSuccessfulStatusChange() {
        assertThrows(IllegalStateException.class,()->tx(()->{
            lifecycle.updateStatus(WAREHOUSE,1); assertEquals(1,status()); throw new IllegalStateException("rollback");
        }));
        assertEquals(0,status());
    }
    @Test void readOnlyAvailabilityDoesNotLockAndTransactionalAvailabilityUsesSharedLock() {
        warehouses.requireAvailable(WAREHOUSE,"只读选择");
        warehouses.requireAvailableByCode(CODE,"只读选择");
        assertTrue(trace.sql.stream().noneMatch(s->s.contains("for share")));
        trace.sql.clear();
        tx(()->{warehouses.requireAvailable(WAREHOUSE,"入库保存");warehouses.requireAvailableByCode(CODE,"库存记账");});
        assertEquals(2,trace.sql.stream().filter(s->s.contains("for share")).count());
    }
    @ParameterizedTest @ValueSource(strings={"purchase_inbound","product_inbound","material_requisition"})
    void saveFirstHoldsSharedLockAndDisableSeesCommittedUnfinishedDocument(String kind) throws Exception {
        ExecutorService executor=Executors.newFixedThreadPool(2);
        CountDownLatch saved=new CountDownLatch(1),release=new CountDownLatch(1);
        try {
            Future<?> save=worker(executor,"save-first",()->tx(()->{
                warehouses.requireAvailable(WAREHOUSE,"保存单据");
                document(kind,1,"draft",TENANT,TENANT,WAREHOUSE,false,false);saved.countDown();await(release);
            }));
            await(saved);
            Future<?> stop=worker(executor,"stop-after-save",()->rejected("尚未处理完"));
            assertWaiting(stop); release.countDown(); save.get(10,TimeUnit.SECONDS);stop.get(10,TimeUnit.SECONDS);
            assertEquals(0,status());
        } finally { release.countDown();shutdown(executor); }
    }
    @Test void disableFirstHoldsExclusiveLockAndBlockedWriterRejectsAfterCommit() throws Exception {
        ExecutorService executor=Executors.newFixedThreadPool(2);
        CountDownLatch disabled=new CountDownLatch(1),release=new CountDownLatch(1);
        try {
            Future<?> stop=worker(executor,"stop-first",()->tx(()->{
                lifecycle.updateStatus(WAREHOUSE,1);disabled.countDown();await(release);
            }));
            await(disabled);
            Future<?> save=worker(executor,"save-after-stop",()->{
                assertTrue(assertThrows(ServiceException.class,()->stock.increaseStock(adjust("blocked-write"))).getMessage().contains("停用"));
            });
            assertWaiting(save);release.countDown();stop.get(10,TimeUnit.SECONDS);save.get(10,TimeUnit.SECONDS);
            assertEquals(1,status());
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=?",Integer.class,TENANT));
        } finally { release.countDown();shutdown(executor); }
    }
    @Test void realSingleAndBatchPostingAcquireWarehouseBeforeMaterialIncludingQueuedDisable() throws Exception {
        for(Runnable posting:Arrays.<Runnable>asList(()->stock.increaseStock(adjust("single-in")),
                ()->stock.decreaseStock(adjust("single-out")),()->batchIn("batch-in"))) {
            trace.reset();posting.run();
            int warehouseLock=-1,materialLock=-1;
            for(int i=0;i<trace.sql.size();i++) {
                String query=trace.sql.get(i);
                if(warehouseLock<0&&query.contains("project_warehouse")&&query.contains("for share"))warehouseLock=i;
                if(materialLock<0&&query.contains("from project_material ")&&query.contains("for update"))materialLock=i;
            }
            assertTrue(warehouseLock>=0&&materialLock>warehouseLock,"每次独立过账均须先取得仓S，再申请物料锁");
        }
        trace.reset();
        ExecutorService executor=Executors.newFixedThreadPool(3);
        trace.pauseBefore("single-paused");
        try {
            Future<?> single=worker(executor,"single-paused",()->stock.increaseStock(adjust("single-concurrent")));
            await(trace.reached);
            Future<?> stop=worker(executor,"stop-queued",()->rejected("库存尚未清零"));
            assertWaiting(stop);
            Future<?> batch=worker(executor,"batch-queued",()->batchIn("batch-concurrent"));
            assertWaiting(batch);
            trace.release.countDown();
            single.get(10,TimeUnit.SECONDS);stop.get(10,TimeUnit.SECONDS);batch.get(10,TimeUnit.SECONDS);
            assertEquals(0,status());
            assertEquals(5,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=?",Integer.class,TENANT));
        } finally { if(trace.release!=null)trace.release.countDown();shutdown(executor); }
    }
    private void rejected(String reason) {
        ServiceException ex=assertThrows(ServiceException.class,()->lifecycle.updateStatus(WAREHOUSE,1));
        assertTrue(ex.getMessage().contains(reason),ex.getMessage());assertEquals(0,status());
    }
}
