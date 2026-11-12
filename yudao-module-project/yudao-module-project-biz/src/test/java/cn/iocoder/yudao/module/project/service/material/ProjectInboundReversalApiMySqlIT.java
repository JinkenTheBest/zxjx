package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.*;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;

/** 实际HTTP/方法安全 → 冲销/中心 → MyBatis/MySQL/Flowable事务。非运行服务E3。 */
class ProjectInboundReversalApiMySqlIT extends ProjectInboundReversalApiMySqlSupport {
    final ObjectMapper json=new ObjectMapper();
    @ParameterizedTest @ValueSource(strings={PURCHASE_INBOUND,PRODUCT_INBOUND})
    void realSubmitTodoDetailRejectReapplyApproveOnceAndHistory(String type)throws Exception{
        postSource(type);long first=submitHttp(type,"r1","第一次原因");String pi=process(first),task=task(first);
        assertEquals("processing",state(first));stock("10");
        JsonNode todo=ok(get("/project/approval/task/todo-page").param("applicationType","inbound_reversal"));
        assertEquals(1,todo.path("data").path("total").asInt());assertEquals(pi,todo.at("/data/list/0/processInstanceId").asText());
        JsonNode detail=ok(get("/project/approval/task/detail").param("processInstanceId",pi).param("taskId",task));
        assertEquals("第一次原因",detail.at("/data/inboundReversal/application/reason").asText());assertEquals("11",detail.at("/data/inboundReversal/application/warehouseId").asText());
        assertEquals("物料库",detail.at("/data/inboundReversal/application/warehouseName").asText());assertEquals(task,detail.at("/data/approvalDetail/todoTask/id").asText());
        assertTrue(detail.at("/data/aiResult").isNull());assertEquals(0,detail.at("/data/versionChain").size());
        decision(task,false,200);assertEquals("rejected",state(first));stock("10");
        long second=submitHttp(type,"r2","第二次原因");assertNotEquals(first,second);assertNotEquals(pi,process(second));
        JsonNode history=ok(get("/project/inbound-reversal/history").param("sourceType",type).param("sourceDocumentId","100").param("warehouseId","11"));
        assertEquals(2,history.path("data").size());assertEquals("rejected",history.at("/data/0/approvalStatus").asText());assertEquals("第一次原因",history.at("/data/0/reason").asText());
        assertEquals("30",history.at("/data/0/decisionUserId").asText());assertFalse(history.at("/data/0/decisionTime").isNull());
        decision(task(second),true,200);assertEquals("approved",state(second));stock("0");assertEquals(2,count("project_stock_ledger"));
        listener.onApplicationEvent(new BpmProcessInstanceStatusEvent(this).setBusinessKey("inbound_reversal:"+second).setId(process(second)).setProcessDefinitionKey("reversal_test").setStatus(2).setOperatorUserId(30L).setOriginalReason("同意"));
        assertEquals(2,count("project_stock_ledger"));
        JsonNode after=ok(get("/project/inbound-reversal/get").param("id",String.valueOf(second)).param("warehouseId","11"));assertEquals(2,after.at("/data/history").size());
        JsonNode done=ok(get("/project/approval/task/done-page").param("applicationType","inbound_reversal"));assertEquals(2,done.at("/data/total").asInt());
    }
    @Test void realMethodPermissionsProtectSubmitHistoryAndBothApprovalActions()throws Exception{
        postSource(PRODUCT_INBOUND);permissions.allowed.clear();
        response(submission(PRODUCT_INBOUND,"r1","原因"),403);
        response(get("/project/inbound-reversal/history").param("sourceType",PRODUCT_INBOUND).param("sourceDocumentId","100").param("warehouseId","11"),403);
        permissions.allowed.add("project:product-inbound:update");long id=submitHttp(PRODUCT_INBOUND,"r1","原因");
        decision(task(id),true,403);decision(task(id),false,403);assertEquals("processing",state(id));stock("10");
    }
    @ParameterizedTest @ValueSource(strings={"wrongType","wrongWarehouse","hiddenProject","tenant","missing","missingBatch"})
    void realSubmitRejectsIllegalOrInvisibleSource(String mode)throws Exception{
        postSource(PRODUCT_INBOUND);
        if(mode.equals("hiddenProject"))jdbc.update("UPDATE project_product_inbound SET project_id=102");
        if(mode.equals("tenant"))login(2L);
        if(mode.equals("missingBatch"))jdbc.update("DELETE FROM project_stock_batch");
        String payload=payload(mode.equals("wrongType")?PURCHASE_INBOUND:PRODUCT_INBOUND,"r1","原因");
        if(mode.equals("wrongWarehouse"))payload=payload.replace("\"warehouseId\":\"11\"","\"warehouseId\":\"12\"");
        if(mode.equals("missing"))payload=payload.replace("\"sourceDocumentId\":\"100\"","\"sourceDocumentId\":\"999\"");
        JsonNode result=response(post("/project/inbound-reversal/submit").contentType("application/json").content(payload),400);
        assertTrue(result.path("msg").asText().contains("冲销"));assertFalse(result.path("msg").asText().contains("数据库或审批流程操作异常"));assertEquals(0,count("project_inbound_reversal"));
    }
    @ParameterizedTest @ValueSource(strings={"wrongWarehouse","hiddenProject","tenant","wrongType"})
    void readHistoryRechecksSourceWarehouseTenantAndProject(String mode)throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");
        if(mode.equals("hiddenProject"))login(1L,31L);if(mode.equals("tenant"))login(2L);
        response(get("/project/inbound-reversal/history").param("sourceType",mode.equals("wrongType")?PURCHASE_INBOUND:PRODUCT_INBOUND).param("sourceDocumentId","100").param("warehouseId",mode.equals("wrongWarehouse")?"12":"11"),400);
        if(!mode.equals("wrongType"))response(get("/project/inbound-reversal/get").param("id",String.valueOf(id)).param("warehouseId",mode.equals("wrongWarehouse")?"12":"11"),400);
    }
    @Test void consumedOrDisabledSourceDoesNotHideRejectedHistory()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");decision(task(id),false,200);
        fifoService.consume(ProjectStockFifoReqDTO.builder().bizType(MATERIAL_REQUISITION).bizId(900L).projectId(101L).operatorUserId(30L).lines(java.util.Collections.singletonList(ProjectStockFifoReqDTO.Line.builder().bizItemId(901L).warehouseId(11L).materialId(20L).qty(BigDecimal.ONE).build())).build());
        jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=11");
        assertEquals("rejected",ok(get("/project/inbound-reversal/get").param("id",String.valueOf(id)).param("warehouseId","11")).at("/data/application/approvalStatus").asText());
    }
    @Test void unassignedAndForeignAssigneeCannotActAndUnrelatedUserCannotRead()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");String task=task(id);
        login(1L,32L);decision(task,true,400);decision(task,false,400);
        response(get("/project/approval/task/detail").param("processInstanceId",process(id)),400);
        login(1L);engine.getTaskService().setAssignee(task,null);decision(task,true,400);decision(task,false,400);assertEquals("processing",state(id));
    }
    @Test void actualAssigneeWithNoInboundMenuOrProjectAccessCanReadAndAct()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");String task=task(id);engine.getTaskService().setAssignee(task,"31");login(1L,31L);permissions.allowed.clear();permissions.allowed.add("project:approval:update");
        ok(get("/project/approval/task/detail").param("processInstanceId",process(id)).param("taskId",task));
        decision(task,true,200);assertEquals("approved",state(id));assertEquals(Long.valueOf(31L),jdbc.queryForObject("SELECT decision_user_id FROM project_inbound_reversal WHERE id=?",Long.class,id));
        assertEquals("31",jdbc.queryForObject("SELECT creator FROM project_stock_ledger WHERE reverse_flag=1",String.class));
    }
    @Test void foreignTaskIdAndTenantCannotReadAnOtherwiseKnownApplication()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");
        response(get("/project/approval/task/detail").param("processInstanceId",process(id)).param("taskId","foreign"),400);
        login(2L);JsonNode denied=response(get("/project/approval/task/detail").param("processInstanceId",process(id)),400);
        assertEquals("业务审批失败：申请不存在或无权访问",denied.path("msg").asText());
        assertEquals(0,ok(get("/project/approval/task/done-page").param("applicationType","inbound_reversal")).at("/data/total").asInt());
    }
    @ParameterizedTest @ValueSource(strings={"rebind","disable","missing"})
    void savedKeysKeepTodoAndDoneQueryableWithoutCurrentBinding(String mode)throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");
        if(mode.equals("rebind"))jdbc.update("UPDATE project_object_def SET default_process_key='new_key'");
        else if(mode.equals("disable"))jdbc.update("UPDATE project_object_def SET enable_process=0");else jdbc.update("DELETE FROM project_object_def");
        assertEquals(1,ok(get("/project/approval/task/todo-page").param("applicationType","inbound_reversal")).at("/data/total").asInt());
        decision(task(id),false,200);assertEquals(1,ok(get("/project/approval/task/done-page").param("applicationType","inbound_reversal")).at("/data/total").asInt());
        ok(get("/project/approval/task/detail").param("processInstanceId",process(id)));
    }
    @Test void absentReversalConfigurationDoesNotBreakOldTaskPages()throws Exception{
        jdbc.update("DELETE FROM project_object_def");ok(get("/project/approval/task/todo-page"));ok(get("/project/approval/task/done-page"));
    }
    @Test void sharedProcessDoneQueryDoesNotMixNewTypeWithOldBusiness()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");decision(task(id),false,200);
        org.flowable.engine.runtime.ProcessInstance old;
        org.flowable.common.engine.impl.identity.Authentication.setAuthenticatedUserId("30");
        try { old=engine.getRuntimeService().createProcessInstanceBuilder().processDefinitionKey("reversal_test").businessKey("777").tenantId("1").start(); }
        finally { org.flowable.common.engine.impl.identity.Authentication.setAuthenticatedUserId(null); }
        jdbc.update("INSERT INTO project_cost_apply(id,apply_no,project_id,applicant_user_id,applicant_dept_id,cost_type,amount,occur_date,approval_status,process_instance_id,tenant_id) VALUES(777,'OLD',101,30,7,'fixture',1,'2026-10-27','approved',?,1)",old.getId());
        engine.getTaskService().complete(engine.getTaskService().createTaskQuery().processInstanceId(old.getId()).singleResult().getId());
        jdbc.update("INSERT INTO project_object_def(object_code,object_name,table_name,object_type,enable_process,default_process_key,status,tenant_id) VALUES('project_cost_apply','费用','project_cost_apply',1,1,'reversal_test',0,1)");
        JsonNode reversal=ok(get("/project/approval/task/done-page").param("applicationType","inbound_reversal"));assertEquals(1,reversal.at("/data/total").asInt());
        JsonNode cost=ok(get("/project/approval/task/done-page").param("applicationType","cost_apply"));assertEquals(1,cost.at("/data/total").asInt());assertEquals("cost_apply",cost.at("/data/list/0/applicationType").asText());
    }
    @Test void stockFailureRollsBackRealHttpApprovalAndEngineTask()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");String task=task(id);
        jdbc.execute("CREATE TRIGGER ph2036_reversal_fail BEFORE INSERT ON project_stock_ledger FOR EACH ROW BEGIN IF NEW.reverse_flag=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-036 C2 forced stock failure'; END IF; END");
        decision(task,true,400);assertEquals("processing",state(id));stock("10");assertEquals(1,count("project_stock_ledger"));assertNotNull(engine.getTaskService().createTaskQuery().taskId(task).singleResult());
    }
    @Test void clientCannotOverrideApprovalStateOrAuditVariables()throws Exception{
        postSource(PRODUCT_INBOUND);long id=submitHttp(PRODUCT_INBOUND,"r1","原因");String task=task(id);
        for(String key:java.util.Arrays.asList("PROCESS_STATUS","PROCESS_OPERATOR_USER_ID","sourceDocumentId","approvalStatus")){
            JsonNode result=response(put("/project/approval/task/approve").contentType("application/json").content("{\"id\":\""+task+"\",\"reason\":\"同意\",\"variables\":{\""+key+"\":3}}"),400);
            assertTrue(result.path("msg").asText().contains("变量"),result.toString());
        }
        assertEquals("processing",state(id));stock("10");
    }
    @Test void largeIdsAndActorRemainStableInHttpResponse()throws Exception{
        postSource(PRODUCT_INBOUND);jdbc.execute("ALTER TABLE project_inbound_reversal AUTO_INCREMENT=9007199254740993");
        JsonNode submit=ok(post("/project/inbound-reversal/submit").contentType("application/json").content(payload(PRODUCT_INBOUND,"r1","原因").replace("}",",\"applicantUserId\":99,\"approvalStatus\":\"approved\",\"decisionUserId\":99}")));
        assertTrue(submit.path("data").isTextual());assertEquals("9007199254740993",submit.path("data").asText());
        JsonNode detail=ok(get("/project/inbound-reversal/get").param("id",submit.path("data").asText()).param("warehouseId","11"));
        assertTrue(detail.at("/data/application/id").isTextual());assertEquals("30",detail.at("/data/application/applicantUserId").asText());assertEquals("processing",detail.at("/data/application/approvalStatus").asText());
    }
    private String task(long id){return engine.getTaskService().createTaskQuery().processInstanceId(process(id)).singleResult().getId();}
    private long submitHttp(String type,String key,String reason)throws Exception{return Long.parseLong(ok(submission(type,key,reason)).path("data").asText());}
    private MockHttpServletRequestBuilder submission(String type,String key,String reason){return post("/project/inbound-reversal/submit").contentType("application/json").content(payload(type,key,reason));}
    private String payload(String type,String key,String reason){return "{\"sourceType\":\""+type+"\",\"sourceDocumentId\":\"100\",\"warehouseId\":\"11\",\"requestKey\":\""+key+"\",\"reason\":\""+reason+"\"}";}
    private void decision(String task,boolean approve,int status)throws Exception{response(put("/project/approval/task/"+(approve?"approve":"reject")).contentType("application/json").content("{\"id\":\""+task+"\",\"reason\":\""+(approve?"同意":"拒绝原因")+"\"}"),status);}
    private JsonNode ok(MockHttpServletRequestBuilder request)throws Exception{return response(request,200);}
    private JsonNode response(MockHttpServletRequestBuilder request,int status)throws Exception{MvcResult result=http.perform(request).andReturn();String body=result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);assertEquals(status,result.getResponse().getStatus(),body);return json.readTree(body);}
    private void stock(String qty){assertDecimal(qty,jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=20",BigDecimal.class));}
}
