package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockAdjustReqDTO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.lang.reflect.*;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;

class ProjectPurchaseInboundReversalAccessMySqlIT extends ProjectPurchaseInboundReversalAccessMySqlSupport {
    @Test void differentPlansAndMaterialsConfirmConcurrentlyWithoutPostingGapDeadlock() throws Exception {
        jdbc.update("INSERT INTO project_plan_approval(id,plan_no,plan_type,status,applicant_user_id,applicant_dept_id,tenant_id) VALUES(110,'CG-110','purchase','approved',99,9,1)");
        jdbc.update("INSERT INTO project_plan_purchase_item(id,plan_approval_id,material_id,owner_type,project_id,material_name,unit,qty,unit_price,tenant_id) VALUES(112,110,21,'COMPANY',NULL,'物料乙','件',4,3.45,1)");
        long first=service.create(request("COMPANY",null,11,102),7L);
        ProjectPurchaseInboundSaveReqVO secondRequest=request("COMPANY",null,11,112); secondRequest.setPlanApprovalId(110L);
        long second=service.create(secondRequest,7L);
        // 既有空余额隔离本次新增流水间隙锁；两个原计划、物料、余额行都不同。
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version,tenant_id) VALUES(20,0,'A','甲仓',0,0,0,'件',0,1),(21,0,'A','甲仓',0,0,0,'件',0,1)");
        Map<String,List<Map<String,Object>>> costs=snapshot("project_cost_ledger","project_company_cost");
        CountDownLatch reads=new CountDownLatch(2),insert=new CountDownLatch(1);
        ProjectStockLedgerMapper observer=(ProjectStockLedgerMapper)Proxy.newProxyInstance(ProjectStockLedgerMapper.class.getClassLoader(),
                new Class<?>[]{ProjectStockLedgerMapper.class},(proxy,method,args)->{
                    Object result;
                    try { result=method.invoke(ledgers,args); }
                    catch(InvocationTargetException error) { throw error.getCause(); }
                    if("selectCompanyPurchasePostingFact".equals(method.getName())) {
                        assertNull(result,"两个公司确认的原流水键均应尚未写入"); reads.countDown();
                        assertTrue(insert.await(15,TimeUnit.SECONDS),"等待两个真实流水查询返回的栅栏超时");
                    }
                    return result;
                });
        set(stock,"projectStockLedgerMapper",observer);
        ExecutorService workers=Executors.newFixedThreadPool(2); List<Future<Throwable>> results=new ArrayList<>();
        int success=0; List<Integer> sqlErrors=new ArrayList<>();
        try {
            for(long id:new long[]{first,second}) results.add(workers.submit(()->{
                DataPermissionContextHolder.clear(); login(1L);
                try { service.confirm(id,7L); return null; }
                catch(Throwable error) { return error; }
                finally { DataPermissionContextHolder.clear(); cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear(); org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
            }));
            assertTrue(reads.await(15,TimeUnit.SECONDS),"两个不同计划/物料未到真实流水查询检查点"); insert.countDown();
            for(Future<Throwable> result:results) {
                Throwable failure=result.get(20,TimeUnit.SECONDS);
                if(failure==null) { success++; continue; }
                Throwable cause=failure; while(cause!=null && !(cause instanceof SQLException))cause=cause.getCause();
                assertNotNull(cause,"并发失败必须显性说明，不能将超时或装配错误当作死锁："+failure);
                sqlErrors.add(((SQLException)cause).getErrorCode());
            }
        } finally {
            insert.countDown(); workers.shutdownNow(); assertTrue(workers.awaitTermination(20,TimeUnit.SECONDS),"并发事务线程未结束");
            set(stock,"projectStockLedgerMapper",ledgers);
        }
        System.out.println("PH2-029 Service并发结果：成功="+success+"，SQL错误码="+sqlErrors);
        assertEquals(2,success,"不同计划不同物料应均确认成功，SQL错误码="+sqlErrors); assertTrue(sqlErrors.isEmpty());
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_purchase_inbound WHERE status='confirmed'",Integer.class));
        assertEquals(2,count("project_stock_ledger")); assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE reverse_flag=1",Integer.class));
        assertEquals(2,count("project_stock_batch"));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch b JOIN project_stock_ledger l ON l.id=b.stock_ledger_id WHERE l.biz_id=b.source_document_id AND l.biz_item_id=b.source_id AND l.change_qty=b.inbound_qty AND l.unit_price=b.original_unit_price",Integer.class));
        assertDecimal("3",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE material_id=20",BigDecimal.class));
        assertDecimal("4",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE material_id=21",BigDecimal.class));
        assertDecimal("3",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));
        assertDecimal("4",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=21",BigDecimal.class));
        assertEquals(costs,snapshot("project_cost_ledger","project_company_cost"));
    }

    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void companyRejectReapplyApproveAndRepeatKeepCompleteHistory(String mode) {
        scope(mode); long source=confirmed(102); assertNull(plans.selectById(100L));
        Map<String,List<Map<String,Object>>> original=snapshot(factsTables());
        long rejected=submit(source,"first","第一次原因"); assertEquals(original,snapshot(factsTables()));
        assertEquals(rejected,submit(source,"first","第一次原因"));
        reject(()->submit(source,"second","不能重复待办"));
        assertEquals(1,reversalController.history(PURCHASE_INBOUND,source,11L).getData().size());
        assertNull(reversalController.get(rejected,11L).getData().getApplication().getProjectId());
        decide(rejected,false); assertEquals("rejected",state(rejected)); assertEquals(original,snapshot(factsTables()));
        long approved=submit(source,"new","补充新的原因"); assertNotEquals(rejected,approved);
        Map<String,List<Map<String,Object>>> costs=snapshot("project_cost_ledger","project_company_cost");
        decide(approved,true); assertEquals("approved",state(approved));
        assertEquals("reversed",jdbc.queryForObject("SELECT status FROM project_purchase_inbound WHERE id=?",String.class,source));
        assertDecimal("0",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch",BigDecimal.class));
        assertDecimal("0",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance",BigDecimal.class));
        assertEquals(2,count("project_stock_ledger")); assertEquals(costs,snapshot("project_cost_ledger","project_company_cost"));
        Map<String,Object> ledger=jdbc.queryForMap("SELECT * FROM project_stock_ledger WHERE reverse_flag=1");
        assertEquals(jdbc.queryForObject("SELECT id FROM project_stock_ledger WHERE reverse_flag=0",Long.class),ledger.get("reverse_source_id"));
        assertDecimal("-3",(BigDecimal)ledger.get("change_qty")); assertDecimal("2.35",(BigDecimal)ledger.get("unit_price"));
        Map<String,List<Map<String,Object>>> after=snapshot(factsTables()); decide(approved,true); assertEquals(after,snapshot(factsTables()));
        reject(()->submit(source,"third","不允许再次冲销"));
        jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=11");
        List<ProjectInboundReversalRespVO> history=reversalController.history(PURCHASE_INBOUND,source,11L).getData();
        assertEquals(2,history.size()); assertEquals(2,reversalController.get(approved,11L).getData().getHistory().size());
        assertTrue(history.stream().anyMatch(v->"第一次原因".equals(v.getReason())&&"rejected".equals(v.getApprovalStatus())));
        assertNull(plans.selectById(100L)); assertTrue(ledgers.selectPage(new ProjectStockLedgerPageReqVO()).getList().isEmpty());
        assertEquals(2,instances.get());
    }

    @Test void originalPlanNeedNotStillBeApprovedAndCompanyLockOrderIsPreserved() {
        long source=confirmed(102); jdbc.update("UPDATE project_plan_approval SET status='rejected' WHERE id=100"); trace.sql.clear();
        long id=submit(source,"r1","原单冲销"); decide(id,true); assertEquals("approved",state(id));
        int document=firstLock("project_purchase_inbound"),plan=firstLock("project_plan_approval");
        assertTrue(document>=0&&plan>document,trace.sql.toString());
        assertFalse(trace.sql.stream().anyMatch(sql->sql.contains("from project_base")&&sql.contains("for update")));
        assertNull(plans.selectById(100L));
    }

    @ParameterizedTest @ValueSource(strings={"none","self","dept"})
    void exactInternalPostingReplayWorksWhilePublicNullLedgerStaysHidden(String mode) {
        scope(mode); long source=confirmed(102); Map<String,List<Map<String,Object>>> before=snapshot(factsTables());
        stock.increaseStock(posting(source,false)); assertEquals(before,snapshot(factsTables()));
        long id=submit(source,"r1","冲销"); decide(id,true); before=snapshot(factsTables());
        stock.decreaseStock(posting(source,true)); assertEquals(before,snapshot(factsTables()));
        assertNull(ledgers.selectByIdempotencyKey(posting(source,false).getIdempotencyKey()));
        assertTrue(ledgers.selectListByBiz(PURCHASE_INBOUND,source).isEmpty());
    }

    @ParameterizedTest @ValueSource(strings={"tenant","hiddenProject","invalidCompanySource","missingPlan","otherPlanTenant","deletedPlan","wrongWarehouse"})
    void inaccessibleOrInvalidOriginalCannotSubmitOrReadHistory(String mode) {
        long source=confirmed(102);
        if("tenant".equals(mode))login(2);
        if("hiddenProject".equals(mode))jdbc.update("UPDATE project_purchase_inbound SET project_id=201 WHERE id=?",source);
        if("invalidCompanySource".equals(mode))jdbc.update("UPDATE project_purchase_inbound_item SET plan_item_id=101 WHERE inbound_id=?",source);
        if("missingPlan".equals(mode))jdbc.update("UPDATE project_purchase_inbound SET plan_approval_id=999 WHERE id=?",source);
        if("otherPlanTenant".equals(mode))jdbc.update("UPDATE project_plan_approval SET tenant_id=2 WHERE id=100");
        if("deletedPlan".equals(mode))jdbc.update("UPDATE project_plan_approval SET deleted=1 WHERE id=100");
        if("wrongWarehouse".equals(mode))jdbc.update("UPDATE project_purchase_inbound_item SET warehouse_id=12 WHERE inbound_id=?",source);
        Map<String,List<Map<String,Object>>> before=snapshot(factsTables());
        reject(()->submit(source,"r1","冲销"));
        assertThrows(ServiceException.class,()->reversalController.history(PURCHASE_INBOUND,source,11L));
        assertEquals(0,count("project_inbound_reversal")); assertEquals(before,snapshot(factsTables())); assertEquals(0,instances.get());
    }

    @Test void historyAndDetailKeepTenantWarehouseAndOriginalAssociationChecks() {
        long source=confirmed(102); long id=submit(source,"r1","冲销");
        assertThrows(ServiceException.class,()->reversalController.get(id,12L));
        jdbc.update("UPDATE project_inbound_reversal SET project_id=200 WHERE id=?",id);
        assertThrows(ServiceException.class,()->reversalController.get(id,11L));
        assertThrows(ServiceException.class,()->reversalController.history(PURCHASE_INBOUND,source,11L));
        jdbc.update("UPDATE project_inbound_reversal SET project_id=NULL WHERE id=?",id); login(2);
        assertThrows(ServiceException.class,()->reversalController.get(id,11L));
        assertThrows(ServiceException.class,()->decide(id,true));
        assertEquals("processing",state(id));
    }

    @Test void actualMethodSecuritySeparatesQuerySubmitAndNoGrant() {
        long source=confirmed(102); grant("query");
        assertTrue(reversalController.history(PURCHASE_INBOUND,source,11L).getData().isEmpty());
        assertThrows(AccessDeniedException.class,()->submit(source,"r1","冲销"));
        grant("update"); long id=submit(source,"r1","冲销");
        assertThrows(AccessDeniedException.class,()->reversalController.history(PURCHASE_INBOUND,source,11L));
        assertThrows(AccessDeniedException.class,()->reversalController.get(id,11L));
        grant(); assertThrows(AccessDeniedException.class,()->submit(source,"r2","冲销"));
        assertThrows(AccessDeniedException.class,()->reversalController.get(id,11L)); assertEquals("processing",state(id));
    }

    @ParameterizedTest @ValueSource(strings={"beforeSubmit","beforeApproval","archivedConsumption"})
    void consumedOriginalRefusesEvenWhenOtherInventoryRemains(String point) {
        long source=confirmed(102); Long id="beforeSubmit".equals(point)?null:submit(source,"r1","冲销");
        jdbc.update("UPDATE project_stock_batch SET remaining_qty=2");
        jdbc.update("UPDATE project_stock_balance SET current_qty=100,available_qty=100");
        jdbc.update("UPDATE project_material SET current_stock=100,available_stock=100 WHERE id=20");
        if("archivedConsumption".equals(point)) {
            jdbc.update("UPDATE project_stock_batch SET remaining_qty=inbound_qty");
            jdbc.update("INSERT INTO project_stock_batch_consumption(batch_id,biz_type,biz_id,biz_item_id,stock_ledger_id,qty,unit_price,amount,price_version,deleted,tenant_id) SELECT id,'material_requisition',999,999,999,1,2.35,2.35,0,1,1 FROM project_stock_batch");
        }
        Map<String,List<Map<String,Object>>> before=snapshot(factsTables());
        ServiceException error=assertThrows(ServiceException.class,()->{if(id==null)submit(source,"r1","冲销");else decide(id,true);});
        assertTrue(error.getMessage().contains("已有领用"),error.getMessage()); assertEquals(before,snapshot(factsTables()));
        if(id!=null)assertEquals("processing",state(id)); else assertEquals(0,count("project_inbound_reversal"));
    }

    @Test void secondReverseLineSqlFailureRollsBackAllStockApplicationAndCosts() {
        long source=confirmed(102,103); long id=submit(source,"r1","冲销");
        Map<String,List<Map<String,Object>>> before=snapshot(factsTables());
        jdbc.execute("CREATE TRIGGER ph2029_reversal_fail BEFORE INSERT ON project_stock_ledger FOR EACH ROW BEGIN IF NEW.reverse_flag=1 AND NEW.material_id=21 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-029 second reversal failure'; END IF; END");
        assertThrows(ServiceException.class,()->decide(id,true)); assertEquals(before,snapshot(factsTables())); assertEquals("processing",state(id));
    }

    @Test void reverseSourceKeyCannotPointToAnotherOriginalOrAnotherTenant() {
        long source=confirmed(102); ProjectStockAdjustReqDTO req=posting(source,true);
        jdbc.update("INSERT INTO project_stock_ledger(material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,before_qty,after_qty,unit_price,amount,idempotency_key,reverse_flag,tenant_id) VALUES(20,NULL,?,999,999,'in','A',3,0,3,2.35,7.05,'other-original',0,1),(20,NULL,?,998,998,'in','A',3,0,3,2.35,7.05,'other-tenant',0,2)",PURCHASE_INBOUND,PURCHASE_INBOUND);
        Map<String,List<Map<String,Object>>> before=snapshot(factsTables()); req.setReverseSourceIdempotencyKey("other-original");
        assertThrows(ServiceException.class,()->stock.decreaseStock(req)); assertEquals(before,snapshot(factsTables()));
        req.setReverseSourceIdempotencyKey("other-tenant"); assertThrows(ServiceException.class,()->stock.decreaseStock(req)); assertEquals(before,snapshot(factsTables()));
    }

    private ServiceException reject(org.junit.jupiter.api.function.Executable action) {
        ServiceException error=assertThrows(ServiceException.class,action); assertFalse(error.getMessage().contains("数据库或审批流程操作异常"),error.getMessage()); return error;
    }
    private int firstLock(String table) {
        for(int i=0;i<trace.sql.size();i++){String sql=trace.sql.get(i);int from=sql.indexOf(" from ");if(from>=0&&sql.substring(from).startsWith(" from "+table+" ")&&sql.contains(" for update"))return i;} return -1;
    }
}
