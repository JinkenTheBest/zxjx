package cn.iocoder.yudao.module.project.service.stockcost;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.bpm.enums.definition.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.flowable.bpmn.model.*;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;
import javax.annotation.Resource;
import java.util.*;

/** 新领域流程契约、权限与保存快照；不改变公共BPM的其它业务。 */
@Service @Slf4j
public class ProjectStockCostAdjustmentProcessGate {
    public static final String OBJECT="project_stock_cost_adjustment", PREFIX="stock_cost_adjustment:";
    public static final String WAREHOUSE="stock_cost_warehouse_check", FINANCE="stock_cost_finance_post", GATEWAY="stock_cost_post_result";
    public static final String RESULT="stockCostPostingResult", BINDING="stockCostTaskBinding";
    @Resource private RepositoryService repositoryService;
    @Resource private PermissionApi permissionApi;
    @Resource private ProjectStockCostAdjustmentProcessMapper mapper;
    @Resource private ProjectOperationLogService operationLogs;

    public void permit(Long actor,String action) {
        String name;
        switch(action){case "create":name="创建草稿";break;case "update":name="修改草稿";break;case "submit":name="提交";break;case "check":name="仓库核对";break;case "finance":name="财务审核入账";break;default:throw new ServiceException(400,"库存成本调整流程失败：操作类型无效");}
        require(actor!=null && actor>0 && permissionApi.hasAnyPermissions(actor,"project:stock-cost-adjustment:"+action),"当前操作人没有成本调整"+name+"权限");
    }
    public ProcessDefinition definition(String key) {
        require(StrUtil.isNotBlank(key),"请选择已发布的审批流程");
        ProcessDefinition d=repositoryService.createProcessDefinitionQuery().processDefinitionKey(key)
                .processDefinitionTenantId(String.valueOf(tenant())).latestVersion().singleResult();
        require(d!=null && !d.isSuspended(),"审批流程未发布或已停用，请完成配置后提交");
        validateModel(repositoryService.getBpmnModel(d.getId()));return d;
    }
    public void validateModel(BpmnModel model) {
        require(model!=null,"审批流程模型不存在，请完成配置");
        org.flowable.bpmn.model.Process p=model.getMainProcess();
        require(p!=null,"审批流程模型不存在");
        FlowElement warehouseNode = p.getFlowElement(WAREHOUSE);
        FlowElement financeNode = p.getFlowElement(FINANCE);
        FlowElement resultNode = p.getFlowElement(GATEWAY);
        Map<String, String> missingNodes = new LinkedHashMap<>();
        if (!(warehouseNode instanceof UserTask)) missingNodes.put(WAREHOUSE, "仓库核对");
        if (!(financeNode instanceof UserTask)) missingNodes.put(FINANCE, "财务审核");
        if (!(resultNode instanceof ExclusiveGateway)) missingNodes.put(GATEWAY, "入账结果");
        if (!missingNodes.isEmpty()) {
            String names = "“" + String.join("”、“", missingNodes.values()) + "”";
            log.warn("库存成本调整流程校验失败：缺少{}节点，固定节点编号为{}", names, missingNodes.keySet());
            throw new ServiceException(400,
                    "库存成本调整流程失败：已发布的审批流程缺少" + names + "节点，请联系管理员修正流程配置");
        }
        UserTask warehouse = (UserTask) warehouseNode;
        UserTask finance = (UserTask) financeNode;
        require(p.findFlowElementsOfType(UserTask.class).size()==2,"请配置仓库核对、财务审核两个业务人工节点");
        for(UserTask task:Arrays.asList(warehouse,finance)) {
            synchronous(task);
            require(task.getLoopCharacteristics()==null && !task.isAsynchronous() && task.getSkipExpression()==null,"业务阶段须逐轮同步人工办理");
            require(Objects.equals(1,BpmnModelUtils.parseApproveType(task)),"成本调整业务节点必须配置人工审批");
            require(BpmnModelUtils.parseRejectHandlerType(task)==BpmUserTaskRejectHandlerTypeEnum.FINISH_PROCESS_INSTANCE,"拒绝必须结束原申请，重核使用结果回路");
            Integer empty=BpmnModelUtils.parseAssignEmptyHandlerType(task), same=BpmnModelUtils.parseAssignStartUserHandlerType(task);
            require(!Objects.equals(empty,1) && !Objects.equals(empty,2) && !Objects.equals(same,2) && !Objects.equals(same,3),"成本调整节点不能配置自动办理");
        }
        require(warehouse.getOutgoingFlows().size()==1 && FINANCE.equals(warehouse.getOutgoingFlows().get(0).getTargetRef()),"仓库核对后必须进入财务审核");
        require(finance.getOutgoingFlows().size()==1 && GATEWAY.equals(finance.getOutgoingFlows().get(0).getTargetRef()),"财务审核后必须进入结果网关");
        ExclusiveGateway gateway = (ExclusiveGateway) resultNode;
        synchronous(gateway);require(gateway.getOutgoingFlows().size()==2,"结果网关须有入账结束和回仓重核两条分支");
        boolean posted=false,recheck=false;
        for(SequenceFlow flow:gateway.getOutgoingFlows()) {
            String expression=flow.getConditionExpression()==null?"":flow.getConditionExpression().replaceAll("\\s+","").replace('"','\'');
            if(("${"+RESULT+"=='POSTED'}").equals(expression)) {posted=p.getFlowElement(flow.getTargetRef()) instanceof EndEvent;if(posted)synchronous((FlowNode)p.getFlowElement(flow.getTargetRef()));}
            if(("${"+RESULT+"=='RECHECK_REQUIRED'}").equals(expression)) recheck=WAREHOUSE.equals(flow.getTargetRef());
        }
        require(posted && recheck,"请按服务端入账结果配置结束与回仓重核条件");
        List<StartEvent> starts=p.findFlowElementsOfType(StartEvent.class);
        require(starts.size()==1 && starts.get(0).getOutgoingFlows().size()==1 && WAREHOUSE.equals(starts.get(0).getOutgoingFlows().get(0).getTargetRef()),"流程必须从仓库核对开始");
        synchronous(starts.get(0));
    }
    private void synchronous(FlowNode node){require(!node.isAsynchronous() && !node.isAsynchronousLeave(),"成本调整阶段与结果网关必须同步进入和离开，请修正流程配置");}
    public Map<String,Object> uniqueLog(Long id,String action,String taskId,boolean required) {
        List<Map<String,Object>> found=new ArrayList<>();
        // 仅本域已校验任务的绑定历史；保留租户/对象/申请/动作/任务限定，不扩大普通项目日志权限。
        List<String> snapshots=cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(()->mapper.snapshots(tenant(),id,action,taskId));
        for(String json:snapshots) {
            Map<String,Object> map=JsonUtils.parseObject(json,Map.class);
            if(taskId==null || taskId.equals(map.get("taskId"))) found.add(map);
        }
        require(found.size()<=1 && (!required || found.size()==1),"原流程绑定或操作历史缺失、重复");
        return found.isEmpty()?null:found.get(0);
    }
    public void audit(ProjectStockCostAdjustmentDO a,Long actor,String action,String name,Map<String,Object> before,Map<String,Object> after,String reason) {
        require(operationLogs.createOperationLog(ProjectOperationLogCreateReqDTO.builder().objectCode(OBJECT).bizId(a.getId())
                .actionType(action).actionName(name).operatorUserId(actor).reason(reason)
                .beforeSnapshot(strings(before)).afterSnapshot(strings(after)).build())!=null,"操作历史保存失败");
    }
    public static Map<String,Object> snapshot(Object value){return strings(BeanUtil.beanToMap(value));}
    public static Map<String,Object> strings(Map<String,Object> source){Map<String,Object> result=new LinkedHashMap<>();source.forEach((key,value)->{
        if(value instanceof Map)value=strings((Map<String,Object>)value);
        else if(value!=null && !(value instanceof Boolean) && !(value instanceof Collection))value=value.toString();
        result.put(key,value);});return result;}
    public static long tenant(){return TenantContextHolder.getRequiredTenantId();}
    public static ServiceException commandFailure(String node,RuntimeException cause){
        if(cause instanceof ServiceException){log.warn("库存成本调整{}失败：{}",node,cause.getMessage());return (ServiceException)cause;}
        if(cause.getCause() instanceof ServiceException){ServiceException business=(ServiceException)cause.getCause();log.warn("库存成本调整{}失败：{}",node,business.getMessage());return business;}
        log.error("库存成本调整{}失败：数据或审批处理异常，事务将回滚",node,cause);
        ServiceException error=new ServiceException(400,"库存成本调整"+node+"失败：处理异常，请刷新后重试");
        error.initCause(cause);return error;
    }
    public static void require(boolean valid,String reason){if(!valid){log.warn("库存成本调整流程失败：{}",reason);throw new ServiceException(400,"库存成本调整流程失败："+reason);}}
}
