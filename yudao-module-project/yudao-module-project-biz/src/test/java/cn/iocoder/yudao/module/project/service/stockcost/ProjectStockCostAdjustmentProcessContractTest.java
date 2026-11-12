package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigServiceImpl;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectStockCostAdjustmentProcessContractTest {
    @Test void unconfiguredProcessFailsInChineseWithoutLegacyFallback() throws Exception {
        ProjectApplicationProcessConfigServiceImpl service=new ProjectApplicationProcessConfigServiceImpl();
        ReflectionTestUtils.setField(service,"objectDefMapper",mock(ProjectObjectDefMapper.class));
        java.lang.reflect.Method method=null;
        for(java.lang.reflect.Method m:service.getClass().getMethods()) if(m.getName().equals("getStockCostAdjustmentProcessKey")) method=m;
        assertNotNull(method,"成本调整独立配置解析尚未实现");
        java.lang.reflect.Method actual=method;
        java.lang.reflect.InvocationTargetException error=assertThrows(java.lang.reflect.InvocationTargetException.class,()->actual.invoke(service));
        assertTrue(error.getCause().getMessage().contains("库存成本调整"));
        assertTrue(error.getCause().getMessage().contains("配置"));
    }
    @Test void applicationContractIsAvailableForRealWorkflow() {
        assertDoesNotThrow(()->Class.forName("cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentApplicationService"),"成本调整应用服务尚未实现");
    }
    @Test void requestKeyMatchesTheExisting64CharacterColumn() {
        ProjectStockCostAdjustmentCommandDTO.SaveDraft command=new ProjectStockCostAdjustmentCommandDTO.SaveDraft();
        command.setRequestKey(String.join("",java.util.Collections.nCopies(64,"a")));command.setTargetUnitPrice(java.math.BigDecimal.ONE);command.setReason("核定价格");
        ProjectStockCostAdjustmentApplicationService service=new ProjectStockCostAdjustmentApplicationService();
        assertDoesNotThrow(()->ReflectionTestUtils.invokeMethod(service,"validate",command));
        command.setRequestKey(command.getRequestKey()+"a");
        cn.iocoder.yudao.framework.common.exception.ServiceException error=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->ReflectionTestUtils.invokeMethod(service,"validate",command));
        assertTrue(error.getMessage().contains("请求幂等键"));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"start,false","start,true","stock_cost_warehouse_check,false","stock_cost_warehouse_check,true","stock_cost_finance_post,false","stock_cost_finance_post,true","stock_cost_post_result,false","stock_cost_post_result,true","end,false","end,true"})
    void everyReachableBoundaryMustRemainSynchronous(String node,boolean leave) {
        org.flowable.bpmn.model.BpmnModel model=synchronousModel();ProjectStockCostAdjustmentProcessGate gate=new ProjectStockCostAdjustmentProcessGate();
        assertDoesNotThrow(()->gate.validateModel(model));org.flowable.bpmn.model.FlowNode boundary=(org.flowable.bpmn.model.FlowNode)model.getFlowElement(node);
        if(leave)boundary.setAsynchronousLeave(true);else boundary.setAsynchronous(true);
        cn.iocoder.yudao.framework.common.exception.ServiceException error=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->gate.validateModel(model));
        assertTrue(error.getMessage().contains("同步"));
    }
    private org.flowable.bpmn.model.BpmnModel synchronousModel(){
        org.flowable.bpmn.model.BpmnModel model=new org.flowable.bpmn.model.BpmnModel();org.flowable.bpmn.model.Process p=new org.flowable.bpmn.model.Process();p.setId("sync");model.addProcess(p);
        org.flowable.bpmn.model.StartEvent start=new org.flowable.bpmn.model.StartEvent();start.setId("start");p.addFlowElement(start);org.flowable.bpmn.model.EndEvent end=new org.flowable.bpmn.model.EndEvent();end.setId("end");p.addFlowElement(end);
        for(String key:java.util.Arrays.asList(ProjectStockCostAdjustmentProcessGate.WAREHOUSE,ProjectStockCostAdjustmentProcessGate.FINANCE)){org.flowable.bpmn.model.UserTask task=new org.flowable.bpmn.model.UserTask();task.setId(key);p.addFlowElement(task);
            cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils.addExtensionElement(task,"approveType","1");cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils.addExtensionElement(task,"rejectHandlerType","1");}
        org.flowable.bpmn.model.ExclusiveGateway gateway=new org.flowable.bpmn.model.ExclusiveGateway();gateway.setId(ProjectStockCostAdjustmentProcessGate.GATEWAY);p.addFlowElement(gateway);
        flow(p,"start",ProjectStockCostAdjustmentProcessGate.WAREHOUSE,null);flow(p,ProjectStockCostAdjustmentProcessGate.WAREHOUSE,ProjectStockCostAdjustmentProcessGate.FINANCE,null);flow(p,ProjectStockCostAdjustmentProcessGate.FINANCE,ProjectStockCostAdjustmentProcessGate.GATEWAY,null);
        flow(p,ProjectStockCostAdjustmentProcessGate.GATEWAY,"end","${stockCostPostingResult == 'POSTED'}");flow(p,ProjectStockCostAdjustmentProcessGate.GATEWAY,ProjectStockCostAdjustmentProcessGate.WAREHOUSE,"${stockCostPostingResult == 'RECHECK_REQUIRED'}");return model;
    }
    private void flow(org.flowable.bpmn.model.Process process,String from,String to,String condition){org.flowable.bpmn.model.SequenceFlow flow=new org.flowable.bpmn.model.SequenceFlow(from,to);flow.setConditionExpression(condition);process.addFlowElement(flow);((org.flowable.bpmn.model.FlowNode)process.getFlowElement(from)).getOutgoingFlows().add(flow);}
}
