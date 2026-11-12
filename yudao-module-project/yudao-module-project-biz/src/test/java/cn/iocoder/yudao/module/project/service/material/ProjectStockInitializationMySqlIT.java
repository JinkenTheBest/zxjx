package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockInitializationMySqlIT extends ProjectStockInitializationMySqlSupport {
    @Test void restrictedAdminCanInitializeAndReplayWhilePublicQueriesStayFiltered() {
        ProjectStockInitializationRespVO first=service.confirm(req("3","2"));
        String key="stock_initialization:11:20";
        assertNull(read(()->publicLedgers.selectByIdempotencyKey(key)),"普通流水查询仍应遵循项目数据权限");
        assertNull(read(()->publicLogs.selectById(Long.valueOf(first.getInitializationId()))),"普通日志查询仍应遵循项目数据权限");
        assertTrue(trace.sql.stream().anyMatch(sql->sql.contains("project_stock_ledger")&&sql.contains("project_base")),"真实SQL必须包含项目权限过滤对照");
        assertEquals(first,service.confirm(req("3","2")));assertEquals(1,count("project_stock_ledger"));
        login(1L,31L); // 没有任何项目可见范围；内部追溯不以项目可见性作为资格条件。
        assertEquals(first,service.confirm(req("3","2")));assertNull(read(()->publicLedgers.selectByIdempotencyKey(key)));
    }
    @Test void invisibleHistoricalLedgerRejectsBeforeCreatingAnyConfirmation() {
        jdbc.update("INSERT INTO project_stock_ledger(material_id,project_id,biz_type,biz_id,direction,warehouse_code,change_qty,before_qty,after_qty,idempotency_key,tenant_id) VALUES(20,102,'PRODUCT_INBOUND',90,'in','A',1,0,1,'hidden-old',1)");
        assertNull(read(()->publicLedgers.selectByIdempotencyKey("hidden-old")));
        reject(req("1","1"),"已有库存业务记录");assertEquals(1,count("project_stock_ledger"));
        assertEquals(0,count("project_operation_log"));assertEquals(0,count("project_stock_balance"));
    }
    @Test void invisibleOrphanConfirmationRejectsBeforeAnyStockWrite() {
        jdbc.update("INSERT INTO project_operation_log(id,object_code,biz_id,project_id,action_type,action_name,operator_user_id,before_snapshot,after_snapshot,tenant_id) VALUES(90,'project_stock_initialization',20,NULL,'stock_initialization_confirm','首次库存初始化',99,'{}','{\"warehouseId\":\"11\",\"warehouseCode\":\"A\",\"materialId\":\"20\",\"quantity\":\"1\",\"unitPrice\":\"1\"}',1)");
        assertNull(read(()->publicLogs.selectById(90L)));
        reject(req("1","1"),"已有库存业务记录");assertEquals(1,count("project_operation_log"));
        assertEquals(0,count("project_stock_ledger"));assertEquals(0,count("project_stock_batch"));
    }
    @Test void internalPermissionBypassStillEnforcesTenantPluginAndTenantPredicates() {
        ProjectStockInitializationRespVO first=service.confirm(req("3","2"));
        login(2L);
        assertTrue(read(()->facts.selectLedgers(1L,"stock_initialization:11:20")).isEmpty(),"不能通过伪造Mapper租户参数绕过租户插件");
        assertNull(read(()->facts.selectConfirmation(1L,Long.valueOf(first.getInitializationId()))));
        assertTrue(read(()->facts.selectBatches(1L,Long.valueOf(first.getStockLedgerId()))).isEmpty());
        assertEquals(0L,read(()->facts.countLedgerHistory(1L,20L,"A")));
        assertEquals(0L,read(()->facts.countConfirmationHistory(1L,20L,"11","A")));
        reject(req("1","1"),"仓库");
        ProjectStockInitializationReqVO other=req("1","1");other.setWarehouseId("14");other.setMaterialId("21");
        service.confirm(other);assertEquals(2,count("project_stock_ledger"));
    }
    @Test void anotherTenantHistoryDoesNotBlockCurrentWarehouseInitialization() {
        jdbc.update("INSERT INTO project_stock_ledger(material_id,project_id,biz_type,biz_id,direction,warehouse_code,change_qty,before_qty,after_qty,idempotency_key,tenant_id) VALUES(20,201,'PRODUCT_INBOUND',90,'in','A',1,0,1,'hidden-other-tenant',2)");
        service.confirm(req("3","2"));assertEquals(2,count("project_stock_ledger"));
        assertEquals(1L,read(()->facts.countLedgerHistory(1L,20L,"A")));
    }
    @Test void firstConfirmationPersistsThreeLinkedFactsAndExactStock() {
        ProjectStockInitializationRespVO r=service.confirm(req("3","1.23456789"));
        assertEquals("11",r.getWarehouseId());assertEquals("20",r.getMaterialId());assertEquals("30",r.getOperatorUserId());assertNotNull(r.getOperateTime());
        assertDecimal("3.70370367",new BigDecimal(r.getAmount()));
        for(String t:Arrays.asList("project_operation_log","project_stock_ledger","project_stock_batch","project_stock_balance"))assertEquals(1,count(t));
        assertEquals(Long.valueOf(r.getInitializationId()),jdbc.queryForObject("SELECT biz_id FROM project_stock_ledger",Long.class));
        assertEquals(Long.valueOf(r.getInitializationId()),jdbc.queryForObject("SELECT source_id FROM project_stock_batch",Long.class));
        assertEquals(Long.valueOf(r.getStockLedgerId()),jdbc.queryForObject("SELECT stock_ledger_id FROM project_stock_batch",Long.class));
        assertNull(jdbc.queryForObject("SELECT purchase_plan_item_id FROM project_stock_batch",Long.class));
        assertDecimal("1.23456789",jdbc.queryForObject("SELECT original_unit_price FROM project_stock_batch",BigDecimal.class));
        assertDecimal("3.70370367",jdbc.queryForObject("SELECT amount FROM project_stock_ledger",BigDecimal.class));
        assertDecimal("3",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));
        int warehouse=-1,material=-1;for(int i=0;i<trace.sql.size();i++){String sql=trace.sql.get(i);if(warehouse<0&&sql.contains("project_warehouse")&&sql.contains("for share"))warehouse=i;if(material<0&&sql.contains("project_material")&&sql.contains("for update"))material=i;}
        assertTrue(warehouse>=0&&material>warehouse,"必须先仓库共享锁再物料排他锁");
    }
    @ParameterizedTest @NullSource @ValueSource(strings={"-1","0.00001","100000000000000","1E+2147483647"})
    void invalidQuantityFailsAtServiceBeforeAnyWrites(String qty){reject(req(qty,"1"),"初始数量");assertEmpty();}
    @ParameterizedTest @NullSource @ValueSource(strings={"0","-1","0.000000001","10000000000000000","1E+2147483647"})
    void invalidPriceFailsAtServiceBeforeAnyWrites(String price){reject(req("1",price),"初始单价");assertEmpty();}
    @ParameterizedTest @NullSource @ValueSource(strings={"0","-1","3.9","9223372036854775808"})
    void invalidIdsFailAtService(String id){ProjectStockInitializationReqVO r=req("1","1");r.setWarehouseId(id);reject(r,"仓库");r=req("1","1");r.setMaterialId(id);reject(r,"物料");assertEmpty();}
    @Test void nullRequestFailsInChinese(){reject(null,"库存初始化失败");assertEmpty();}
    @Test void missingLoginFails(){SecurityContextHolder.clearContext();reject(req("1","1"),"登录");assertEmpty();}
    @Test void missingTenantFails(){TenantContextHolder.clear();reject(req("1","1"),"登录");assertEmpty();}
    @ParameterizedTest @ValueSource(strings={"13","14","99"})
    void unavailableWarehouseFails(String warehouse){ProjectStockInitializationReqVO r=req("1","1");r.setWarehouseId(warehouse);reject(r,"仓库");assertEmpty();}
    @Test void otherTenantMaterialFails(){ProjectStockInitializationReqVO r=req("1","1");r.setMaterialId("21");assertThrows(ServiceException.class,()->service.confirm(r));assertEmpty();}
    @Test void identicalReplayIgnoresRemainingAndEffectivePrice(){ProjectStockInitializationRespVO a=service.confirm(req("3","1.23456789"));jdbc.update("UPDATE project_stock_batch SET remaining_qty=0,effective_unit_price=7,price_version=1");ProjectStockInitializationRespVO b=service.confirm(req("3.0000","1.23456789"));assertEquals(a,b);assertEquals(1,count("project_stock_ledger"));}
    @Test void changedParamsRejectWithoutNewFacts(){service.confirm(req("3","2"));reject(req("4","2"),"数量或单价");reject(req("3","3"),"数量或单价");assertEquals(1,count("project_stock_ledger"));}
    @ParameterizedTest @ValueSource(strings={"project_operation_log","project_stock_batch"})
    void missingLinkedFactRejects(String table){service.confirm(req("3","2"));jdbc.update("DELETE FROM "+table);reject(req("3","2"),"来源记录不完整");assertEquals(1,count("project_stock_ledger"));}
    @Test void missingLedgerDoesNotReinitialize(){service.confirm(req("3","2"));jdbc.update("DELETE FROM project_stock_ledger");reject(req("3","2"),"已有库存业务记录");assertEquals(1,count("project_operation_log"));}
    @ParameterizedTest @ValueSource(strings={"UPDATE project_stock_batch SET source_id=99","UPDATE project_stock_batch SET source_document_id=99","UPDATE project_stock_batch SET stock_ledger_id=99","UPDATE project_stock_batch SET warehouse_id=12","UPDATE project_stock_batch SET original_unit_price=99","UPDATE project_stock_ledger SET biz_item_id=99","UPDATE project_stock_ledger SET direction='out'","UPDATE project_operation_log SET action_type='wrong'","UPDATE project_operation_log SET tenant_id=2"})
    void corruptedLinksFailClosed(String sql){service.confirm(req("3","2"));jdbc.update(sql);reject(req("3","2"),"来源记录不完整");assertEquals(1,count("project_stock_ledger"));}
    @Test void logicallyDeletedSuccessStillReplaysAndCannotReopen(){ProjectStockInitializationRespVO a=service.confirm(req("3","2"));for(String t:Arrays.asList("project_operation_log","project_stock_ledger","project_stock_batch","project_stock_balance"))jdbc.update("UPDATE "+t+" SET deleted=1");assertEquals(a,service.confirm(req("3","2")));reject(req("1","1"),"数量或单价");}
    @Test void zeroBalanceWithoutHistoryMayInitialize(){jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,current_qty,available_qty,locked_qty,tenant_id) VALUES(20,0,'A',0,0,0,1)");service.confirm(req("1","1"));assertEquals(1,count("project_stock_balance"));}
    @ParameterizedTest @ValueSource(strings={"1","-1","NULL"})
    void invalidExistingBalanceCannotInitialize(String qty){jdbc.execute("ALTER TABLE project_stock_balance MODIFY current_qty DECIMAL(18,4) NULL");jdbc.execute("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,current_qty,available_qty,locked_qty,tenant_id) VALUES(20,0,'A',"+qty+",0,0,1)");reject(req("1","1"),"库存");assertEquals(0,count("project_stock_ledger"));}
    @Test void zeroAfterHistoricalMovementCannotInitialize(){service.confirm(req("3","2"));jdbc.update("UPDATE project_stock_ledger SET idempotency_key='other',biz_type='PRODUCT_INBOUND'");jdbc.update("UPDATE project_stock_balance SET current_qty=0,available_qty=0");reject(req("1","1"),"已有库存业务记录");}
    @ParameterizedTest @ValueSource(strings={"project_stock_ledger","project_stock_batch","project_operation_log"})
    void eachHistoricalFactIndependentlyBlocksAnotherInitialization(String retained){
        service.confirm(req("3","2"));
        for(String table:Arrays.asList("project_stock_ledger","project_stock_batch","project_operation_log")){
            if(!table.equals(retained))jdbc.update("DELETE FROM "+table);
        }
        jdbc.update("UPDATE project_stock_ledger SET idempotency_key='historical' WHERE material_id=20");
        jdbc.update("UPDATE project_stock_balance SET current_qty=0,available_qty=0");
        jdbc.update("UPDATE project_material SET current_stock=0,available_stock=0 WHERE id=20");
        reject(req("1","1"),"已有库存业务记录");assertEquals(1,count(retained));
    }
    @Test void preservedArchivedIdentityBlocksOnlyMaterialWarehouse(){jdbc.update("UPDATE project_warehouse SET code='WH_MATERIAL' WHERE id=11");jdbc.update("UPDATE project_warehouse SET tenant_id=166 WHERE id IN(11,12)");jdbc.update("UPDATE project_material SET tenant_id=166 WHERE id=20");login(166L);jdbc.update("INSERT INTO project_stock_balance(id,material_id,project_id,warehouse_code,current_qty,available_qty,locked_qty,tenant_id,deleted) VALUES(2079772178541174790,20,0,'123',20,20,0,166,1)");reject(req("1","1"),"已有库存业务记录");ProjectStockInitializationReqVO other=req("1","1");other.setWarehouseId("12");service.confirm(other);assertEquals(1,count("project_stock_ledger"));}
    @Test void differentWarehousesAndTenantsHaveIndependentFirstConfirmations(){service.confirm(req("1","2"));ProjectStockInitializationReqVO b=req("2","3");b.setWarehouseId("12");service.confirm(b);login(2L);ProjectStockInitializationReqVO c=req("3","4");c.setWarehouseId("14");c.setMaterialId("21");service.confirm(c);assertEquals(3,count("project_stock_batch"));assertDecimal("3",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));}
    @Test void batchInsertFailureRollsBackEverything(){jdbc.execute("CREATE TRIGGER ph2035_init_fail BEFORE INSERT ON project_stock_batch FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test batch failure'");reject(req("3","2"),"已取消操作");assertEmpty();}
    @Test void oldTwoDecimalColumnsCannotSilentlyRound(){jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(18,2),MODIFY amount DECIMAL(18,2)");reject(req("3","1.23456789"),"精度");assertEmpty();}
    @Test void exactLargestDecimalFieldsRemainWithinCapacity(){ProjectStockInitializationRespVO r=service.confirm(req("99999999999999.9999","9999999999999999.99999999"));assertDecimal(new BigDecimal("99999999999999.9999").multiply(new BigDecimal("9999999999999999.99999999")).toPlainString(),new BigDecimal(r.getAmount()));}
    @Test void smallestPositiveQuantityAndPriceRetainTwelveDigitProduct(){ProjectStockInitializationRespVO r=service.confirm(req("0.0001","0.00000001"));assertEquals("0.000000000001",r.getAmount());assertDecimal(r.getAmount(),jdbc.queryForObject("SELECT amount FROM project_stock_ledger",BigDecimal.class));}
    @Test void simultaneousRequestsOnlyInitializeOnce()throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("init-first");
        try{Future<ProjectStockInitializationRespVO>a=worker(pool,"init-first",req("3","2"));assertTrue(trace.reached.await(8,TimeUnit.SECONDS));Future<ProjectStockInitializationRespVO>b=worker(pool,"init-second",req("3","2"));assertThrows(TimeoutException.class,()->b.get(300,TimeUnit.MILLISECONDS));assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>0);trace.release();assertEquals(a.get(8,TimeUnit.SECONDS),b.get(8,TimeUnit.SECONDS));assertEquals(1,count("project_stock_ledger"));}finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
    }
    @Test void warehouseDisableMustWaitForInitializationSharedLock()throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("init-first");
        try{Future<?>a=worker(pool,"init-first",req("3","2"));assertTrue(trace.reached.await(8,TimeUnit.SECONDS));Future<?>b=pool.submit(()->new TransactionTemplate(tx).execute(s->{jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=11");return null;}));assertThrows(TimeoutException.class,()->b.get(300,TimeUnit.MILLISECONDS));assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits",Integer.class)>0);trace.release();a.get(8,TimeUnit.SECONDS);b.get(8,TimeUnit.SECONDS);assertEquals(1,count("project_stock_ledger"));reject(req("3","2"),"仓库");}finally{trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS));}
    }
    private void reject(ProjectStockInitializationReqVO request,String phrase){ServiceException ex=assertThrows(ServiceException.class,()->service.confirm(request));assertTrue(ex.getMessage().contains(phrase),ex.getMessage());}
}
