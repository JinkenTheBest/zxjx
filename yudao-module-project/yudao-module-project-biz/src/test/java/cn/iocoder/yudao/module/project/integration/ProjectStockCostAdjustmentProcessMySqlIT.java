package cn.iocoder.yudao.module.project.integration;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockCostAdjustmentProcessMySqlIT extends ProjectStockCostAdjustmentProcessMySqlSupport {
    @Test void completeWorkflowPostsBeforeGatewayAndPreservesQuantities() {
        long id=create("full","12");String pi=submit(id);assertEquals("warehouse_pending",state(id));
        assertEquals("finance_pending",approve(id,9));assertEquals("posted",approve(id,8));assertNull(task(id));
        amount("270","SELECT amount FROM project_cost_ledger WHERE id=2000");amount("480","SELECT amount FROM project_company_cost WHERE id=3000");
        amount("480","SELECT after_remaining_amount FROM project_stock_cost_adjustment WHERE id="+id);
        amount("40","SELECT remaining_qty FROM project_stock_batch WHERE id=10");assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));
        assertEquals(2,engine.getHistoryService().createHistoricTaskInstanceQuery().processInstanceId(pi).finished().count());
    }
    @Test void competingPriceReturnsToWarehouseAndPreservesEachRound() {
        long first=create("first","12"),second=create("second","11");submit(first);submit(second);approve(first,9);approve(second,9);approve(first,8);
        String old=task(second).getId();assertEquals("warehouse_pending",approve(second,8));assertNotEquals(old,task(second).getId());
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));
        assertNotNull(jdbc.queryForObject("SELECT decision_reason FROM project_stock_cost_adjustment WHERE id=?",String.class,second));
        approve(second,9);assertNull(jdbc.queryForObject("SELECT decision_reason FROM project_stock_cost_adjustment WHERE id=?",String.class,second));
        assertNull(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(jdbc.queryForObject("SELECT after_snapshot FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_task_complete' ORDER BY id DESC LIMIT 1",String.class,second),java.util.Map.class).get("decisionReason"));
        amount("12","SELECT checked_unit_price FROM project_stock_cost_adjustment WHERE id="+second);assertEquals("posted",approve(second,8));
        amount("250","SELECT amount FROM project_cost_ledger WHERE id=2000");amount("440","SELECT amount FROM project_company_cost WHERE id=3000");
        assertEquals(2,jdbc.queryForObject("SELECT check_round FROM project_stock_cost_adjustment WHERE id=?",Integer.class,second));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_task_complete'",Integer.class,second));
    }
    @Test void configurationMissingKeepsDraftAndDoesNotStartProcess(){long id=create("missing","12");jdbc.update("UPDATE project_object_def SET enable_process=0");rejected(()->submit(id),"配置");assertEquals("draft",state(id));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());}
    @Test void changedDisabledBindingDoesNotLoseRunningInstance(){long id=create("key","12");submit(id);jdbc.update("UPDATE project_object_def SET default_process_key='unrelated',enable_process=0");approve(id,9);assertEquals("posted",approve(id,8));}
    @Test void actualOperatorDoesNotComeFromLoginThread(){long id=create("actor","12");submit(id);org.springframework.security.core.context.SecurityContextHolder.clearContext();approve(id,9);approve(id,8);assertEquals(8L,jdbc.queryForObject("SELECT finance_user_id FROM project_stock_cost_adjustment WHERE id=?",Long.class,id));assertEquals("8",jdbc.queryForObject("SELECT creator FROM project_cost_revision",String.class));}
    @Test void anotherAssigneeAndUnassignedTaskCannotAct(){long id=create("assignee","12");submit(id);assertThrows(RuntimeException.class,()->approve(id,8));engine.getTaskService().setAssignee(task(id).getId(),null);rejected(()->approve(id,9),"实际办理人");assertEquals("warehouse_pending",state(id));}
    @Test void correctAssigneeWithoutStagePermissionCannotAct(){long id=create("permission","12");submit(id);denied.add("9:project:stock-cost-adjustment:check");rejected(()->approve(id,9),"权限");assertEquals("warehouse_pending",state(id));}
    @Test void foreignTenantCannotReadOrBindTask(){long id=create("tenant","12");submit(id);Object command=action(id);login(2);rejected(()->invoke(process,"approve",command,9L),"租户");login(1);assertEquals("warehouse_pending",state(id));}
    @Test void taskFromAnotherApplicationCannotBeUsed(){long a=create("a","12"),b=create("b","13");submit(a);submit(b);Object command=action(a);set(command,"taskId",task(b).getId());rejected(()->invoke(process,"approve",command,9L),"不符");}
    @Test void directBpmApproveCannotForgeRoundOrPostingResult(){long id=create("bypass","12");submit(id);cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO req=new cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO();req.setId(task(id).getId());java.util.Map<String,Object> vars=new java.util.HashMap<>();vars.put("stockCostPostingResult","POSTED");vars.put("stockCostTaskBinding",java.util.Collections.singletonMap("checkRound","100"));req.setVariables(vars);rejected(()->tasks.approveTask(9L,req),"绑定");assertEquals("warehouse_pending",state(id));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));}
    @Test void warehouseRejectKeepsApplicationAndRequiresNewDraft(){long id=create("reject-w","12");submit(id);invoke(process,"reject",action(id),9L);assertEquals("rejected",state(id));Object change=draft("reject-w","13");set(change,"id",id);rejected(()->invoke(application,"updateDraft",change,7L),"草稿");long next=create("retry","13");assertNotEquals(id,next);assertEquals("draft",state(next));}
    @Test void financeRejectDoesNotWriteFinancialFacts(){long id=create("reject-f","12");submit(id);approve(id,9);invoke(process,"reject",action(id),8L);assertEquals("rejected",state(id));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));}
    @Test void failureAfterFinancialWritesRollsBackTaskAndAllFacts(){long id=create("rollback","12");submit(id);approve(id,9);String task=task(id).getId();jdbc.execute("CREATE TRIGGER fail_b1_voucher BEFORE INSERT ON project_stock_cost_voucher FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='B1故障注入'");try{assertThrows(RuntimeException.class,()->approve(id,8));}finally{jdbc.execute("DROP TRIGGER fail_b1_voucher");}assertEquals(task,task(id).getId());assertEquals("finance_pending",state(id));amount("10","SELECT effective_unit_price FROM project_stock_batch WHERE id=10");amount("230","SELECT amount FROM project_cost_ledger WHERE id=2000");assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));assertEquals("posted",approve(id,8));}
    @Test void wrongWarehouseAndMissingBatchAreRejected(){Object c=draft("wrong","12");set(c,"warehouseId",12L);rejected(()->invoke(application,"createDraft",c,7L),"仓库");jdbc.update("UPDATE project_stock_batch SET deleted=1 WHERE id=10");rejected(()->create("batch","12"),"真实批次");}
    @Test void invalidPriceAndReusedRequestCannotChangeFacts(){Object c=draft("invalid","0");rejected(()->invoke(application,"createDraft",c,7L),"正式单价");set(c,"targetUnitPrice",d("1.123456789"));rejected(()->invoke(application,"createDraft",c,7L),"8位");long id=create("repeat","12");assertEquals(id,create("repeat","12"));rejected(()->create("repeat","13"),"请求键");}
    @Test void immutableLogsPreservePriceAndIdsAsStrings(){long id=create("precision","12.12345678");submit(id);approve(id,9);String json=jdbc.queryForObject("SELECT after_snapshot FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_task_complete'",String.class,id);java.util.Map<String,Object> map=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(json,java.util.Map.class);assertEquals("12.12345678",map.get("targetUnitPrice"));assertEquals(String.valueOf(id),map.get("id"));assertEquals("0",map.get("checkedPriceVersion"));}
    @Test void duplicateCompletedCallbackDoesNotIncrementRound(){long id=create("callback","12");submit(id);org.flowable.task.api.Task old=task(id);approve(id,9);cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent event=new cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent(this).setProcessInstanceId(old.getProcessInstanceId()).setProcessDefinitionId(old.getProcessDefinitionId()).setProcessDefinitionKey("stock_cost_test").setTaskId(old.getId()).setTaskDefinitionKey(old.getTaskDefinitionKey()).setTenantId("1");new org.springframework.transaction.support.TransactionTemplate(tx).execute(s->{invoke(listener,"completed",event);return null;});assertEquals(1,jdbc.queryForObject("SELECT check_round FROM project_stock_cost_adjustment WHERE id=?",Integer.class,id));assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_task_complete'",Integer.class,id));}
    @Test void downstreamFailureRollsBackPostedCostsAndCompletion(){
        long id=create("gateway-fail","12");submit(id);approve(id,9);
        java.util.concurrent.atomic.AtomicBoolean reached=new java.util.concurrent.atomic.AtomicBoolean();IllegalStateException fault=new IllegalStateException("B1唯一网关完成故障");
        org.flowable.common.engine.api.delegate.event.FlowableEventListener fail=new org.flowable.common.engine.api.delegate.event.FlowableEventListener(){public void onEvent(org.flowable.common.engine.api.delegate.event.FlowableEvent e){if(e.getType()==org.flowable.common.engine.api.delegate.event.FlowableEngineEventType.PROCESS_COMPLETED){
            assertEquals("posted",state(id));assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));amount("12","SELECT effective_unit_price FROM project_stock_batch WHERE id=10");amount("270","SELECT amount FROM project_cost_ledger WHERE id=2000");amount("480","SELECT amount FROM project_company_cost WHERE id=3000");reached.set(true);throw fault;
        }}public boolean isFailOnException(){return true;}public boolean isFireOnTransactionLifecycleEvent(){return false;}public String getOnTransaction(){return null;}};
        engine.getRuntimeService().addEventListener(fail);try{RuntimeException error=assertThrows(RuntimeException.class,()->approve(id,8));assertTrue(reached.get(),"必须先完成真实财务事实再到唯一故障节点");assertSame(fault,rootCause(error));}finally{engine.getRuntimeService().removeEventListener(fail);}
        assertEquals("finance_pending",state(id));assertNotNull(task(id));amount("10","SELECT effective_unit_price FROM project_stock_batch WHERE id=10");amount("230","SELECT amount FROM project_cost_ledger WHERE id=2000");assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));
    }
    static Throwable rootCause(Throwable error){while(error.getCause()!=null)error=error.getCause();return error;}
    @Test void sourceProjectVisibilityAndCreatePermissionAreChecked(){Object c=draft("permission-create","12");rejected(()->invoke(application,"createDraft",c,9L),"权限");jdbc.update("UPDATE project_purchase_inbound SET project_id=100 WHERE id=10");rejected(()->create("hidden","12"),"访问");}
}

/** 第二轮新增边界；默认全套及定向红均执行真实应用/Flowable/A2。 */
class ProjectStockCostAdjustmentProcessRepairMySqlIT extends ProjectStockCostAdjustmentProcessMySqlSupport {
    @Test void wrappedBusinessFailurePreservesOriginalExceptionAndDraftTransaction(){
        long id=create("wrapped-business","12");String reason=jdbc.queryForObject("SELECT reason FROM project_stock_cost_adjustment WHERE id=?",String.class,id);
        cn.iocoder.yudao.framework.common.exception.ServiceException business=new cn.iocoder.yudao.framework.common.exception.ServiceException(1009004003,"任务(stock_cost_warehouse_check)的候选人未配置");
        java.util.concurrent.atomic.AtomicBoolean reached=new java.util.concurrent.atomic.AtomicBoolean();
        cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi api=org.mockito.Mockito.mock(cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi.class);
        org.mockito.Mockito.when(api.createProcessInstance(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.any())).thenAnswer(call->cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils.executeAuthenticatedUserId(7L,()->{
            jdbc.update("UPDATE project_stock_cost_adjustment SET reason='必须回滚' WHERE id=?",id);reached.set(true);throw business;
        }));set(application,"processInstanceApi",api);
        cn.iocoder.yudao.framework.common.exception.ServiceException actual=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->submit(id));
        assertTrue(reached.get());assertSame(business,actual);assertEquals(Integer.valueOf(1009004003),actual.getCode());assertEquals(business.getMessage(),actual.getMessage());
        assertEquals("draft",state(id));assertEquals(reason,jdbc.queryForObject("SELECT reason FROM project_stock_cost_adjustment WHERE id=?",String.class,id));
        assertNull(jdbc.queryForObject("SELECT process_instance_id FROM project_stock_cost_adjustment WHERE id=?",String.class,id));
        assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_submit'",Integer.class,id));
    }
    @Test void changingDraftSourceClearsNullableSnapshotsAndKeepsAuditConsistent(){
        jdbc.update("UPDATE project_stock_batch SET material_code='OLD',spec_model='旧规格',unit='旧单位' WHERE id=10");long id=create("nullable","12");secondWarehouseAndPurchaseBatch();
        jdbc.update("UPDATE project_stock_batch SET material_code=NULL,spec_model=NULL,unit=NULL WHERE id=11");Object change=draft("nullable","13");set(change,"id",id);set(change,"sourceDocumentId",11L);set(change,"sourceItemId",11L);set(change,"warehouseId",12L);invoke(application,"updateDraft",change,7L);
        java.util.Map<String,Object> row=jdbc.queryForMap("SELECT source_document_id,material_code,spec_model,unit FROM project_stock_cost_adjustment WHERE id=?",id);assertEquals(11L,((Number)row.get("source_document_id")).longValue());
        assertNull(row.get("material_code"));assertNull(row.get("spec_model"));assertNull(row.get("unit"));
        java.util.Map<String,Object> audit=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(jdbc.queryForObject("SELECT after_snapshot FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_update'",String.class,id),java.util.Map.class);
        assertEquals("11",audit.get("sourceDocumentId"));assertNull(audit.get("materialCode"));assertNull(audit.get("specModel"));assertNull(audit.get("unit"));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"create,创建草稿","update,修改草稿","submit,提交","approve,审批通过","reject,审批拒绝"})
    void unknownCommandFailureHasChineseNodeAndRollsBack(String actionName,String node){
        final long id="create".equals(actionName)?0:create("command-error","12");boolean taskAction="approve".equals(actionName)||"reject".equals(actionName);
        if(taskAction)submit(id);final String oldTask=taskAction?task(id).getId():null;java.util.concurrent.atomic.AtomicBoolean reached=new java.util.concurrent.atomic.AtomicBoolean();IllegalStateException fault=new IllegalStateException("B1_PRIVATE_TECHNICAL_DETAIL");
        if(taskAction){Runnable fail=()->{reached.set(true);throw fault;};if("approve".equals(actionName))afterBefore=fail;else afterResult=fail;}
        else jdbc.execute("CREATE TRIGGER fail_b1_log BEFORE INSERT ON project_operation_log FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='B1_PRIVATE_TECHNICAL_DETAIL'");
        try{cn.iocoder.yudao.framework.common.exception.ServiceException error=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->{
            if("create".equals(actionName))create("command-create","12");
            else if("update".equals(actionName)){Object c=draft("command-error","13");set(c,"id",id);invoke(application,"updateDraft",c,7L);}
            else if("submit".equals(actionName))submit(id);
            else invoke(process,actionName,action(id),9L);
        });assertTrue(error.getMessage().contains(node),error.getMessage());assertFalse(error.getMessage().contains("B1_PRIVATE_TECHNICAL_DETAIL"));
            if(taskAction){assertTrue(reached.get());assertSame(fault,ProjectStockCostAdjustmentProcessMySqlIT.rootCause(error));}
            else assertTrue(ProjectStockCostAdjustmentProcessMySqlIT.rootCause(error).getMessage().contains("B1_PRIVATE_TECHNICAL_DETAIL"));
        }finally{afterBefore=null;afterResult=null;if(!taskAction)jdbc.execute("DROP TRIGGER fail_b1_log");}
        if(id==0)assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_adjustment",Integer.class));
        else if(taskAction){assertEquals("warehouse_pending",state(id));assertEquals(oldTask,task(id).getId());assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type IN('stock_cost_task_bind','stock_cost_reject')",Integer.class,id));}
        else {assertEquals("draft",state(id));amount("12","SELECT target_unit_price FROM project_stock_cost_adjustment WHERE id="+id);assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());}
    }
    @Test void realCandidateSelectionValidatesFinanceAndRecheckWarehouse() {
        deploy("stock_cost_test",true);long id=create("selected","11");
        Object submission=instance("service.stockcost.ProjectStockCostAdjustmentCommandDTO$Submit");set(submission,"adjustmentId",id);
        set(submission,"startUserSelectAssignees",java.util.Collections.singletonMap("stock_cost_warehouse_check",java.util.Collections.singletonList(9L)));
        String pi=(String)invoke(application,"submit",submission,7L);assertEquals("9",task(id).getAssignee());
        rejected(()->approve(id,9),"审批人");Object check=action(id);set(check,"nextAssignees",java.util.Collections.singletonMap("stock_cost_finance_post",java.util.Collections.singletonList(8L)));
        assertEquals("finance_pending",invoke(process,"approve",check,9L));assertEquals("8",task(id).getAssignee());
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=12,price_version=1 WHERE id=10");
        engine.getRuntimeService().removeVariable(pi,cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_START_USER_SELECT_ASSIGNEES);
        cn.iocoder.yudao.framework.common.exception.ServiceException missing=rejected(()->approve(id,8),"候选人未配置");assertEquals(Integer.valueOf(1009004003),missing.getCode());assertEquals("finance_pending",state(id));
        Object finance=action(id);set(finance,"nextAssignees",java.util.Collections.singletonMap("stock_cost_warehouse_check",java.util.Collections.singletonList(9L)));
        assertEquals("warehouse_pending",invoke(process,"approve",finance,8L));assertEquals("9",task(id).getAssignee());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));
    }
    @Test void concurrentPriceChangeAfterPredictionRollsBackWholeApproval() throws Exception {
        long first=create("predict-first","12"),second=create("predict-second","11");submit(first);submit(second);approve(first,9);approve(second,9);String oldTask=task(second).getId();
        java.util.concurrent.CountDownLatch predicted=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
        afterBefore=()->{if(Thread.currentThread().getName().equals("B1-prediction")){predicted.countDown();try{assertTrue(release.await(30,java.util.concurrent.TimeUnit.SECONDS));}catch(InterruptedException e){throw new AssertionError(e);}}};
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"B1-prediction"));
        java.util.concurrent.Future<String> work=pool.submit(()->{login(1);try{return approve(second,8);}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext();}});
        try{assertTrue(predicted.await(30,java.util.concurrent.TimeUnit.SECONDS));assertEquals("posted",approve(first,8));release.countDown();
            java.util.concurrent.ExecutionException error=assertThrows(java.util.concurrent.ExecutionException.class,()->work.get(30,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(error.getCause() instanceof cn.iocoder.yudao.framework.common.exception.ServiceException);assertTrue(error.getCause().getMessage().contains("预测"),error.getCause().getMessage());
        }finally{release.countDown();afterBefore=null;pool.shutdownNow();}
        assertEquals("finance_pending",state(second));assertEquals(oldTask,task(second).getId());assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log WHERE biz_id=? AND action_type='stock_cost_recheck_required'",Integer.class,second));
        assertEquals("warehouse_pending",approve(second,8));
    }
    @Test void concurrentDraftRequestsDoNotTakeMissingKeyGapLocks() throws Exception {
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(2);java.util.concurrent.CountDownLatch start=new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Long>> calls=new java.util.ArrayList<>();
        for(int i=0;i<2;i++){final String key="concurrent-"+i;calls.add(pool.submit(()->{login(1);try{start.await();return create(key,"12");}finally{cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();org.springframework.security.core.context.SecurityContextHolder.clearContext();}}));}
        try{start.countDown();assertNotEquals(calls.get(0).get(30,java.util.concurrent.TimeUnit.SECONDS),calls.get(1).get(30,java.util.concurrent.TimeUnit.SECONDS));}finally{pool.shutdownNow();}
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_adjustment",Integer.class));
    }
}
