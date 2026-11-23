package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.bpm.api.event.*;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.*;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper;
import org.flowable.engine.*;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCommandDTO.*;

/** 人工动作与同步完成回调；财务核心加入当前审批事务，结果先于网关执行。 */
@Service
public class ProjectStockCostAdjustmentProcessService {
    @Resource private ProjectStockCostAdjustmentProcessMapper mapper;
    @Resource private ProjectStockCostAdjustmentProcessGate gate;
    @Resource private ProjectStockCostAdjustmentPostingService postingService;
    @Resource private BpmTaskService bpmTaskService;
    @Resource private TaskService taskService;
    @Resource private RuntimeService runtimeService;
    @Resource private HistoryService historyService;

    @Transactional(rollbackFor=Exception.class)
    public String approve(TaskAction command,Long actor) {
        try {
        ProjectStockCostAdjustmentDO a=bind(command,actor,"approve");
        BpmTaskApproveReqVO request=new BpmTaskApproveReqVO();request.setId(command.getTaskId());request.setReason(command.getReason());
        request.setAttachments(command.getAttachments());request.setSignPicUrl(command.getSignPicUrl());request.setNextAssignees(command.getNextAssignees());
        bpmTaskService.approveTask(actor,request);
        return mapper.lock(tenant(),a.getId()).getStatus();
        }catch(RuntimeException e){throw commandFailure("审批通过",e);}
    }
    @Transactional(rollbackFor=Exception.class)
    public void reject(TaskAction command,Long actor) {
        try {
        require(command!=null && command.getReason()!=null && !command.getReason().trim().isEmpty(),"拒绝原因不能为空");
        bind(command,actor,"reject");
        BpmTaskRejectReqVO request=new BpmTaskRejectReqVO();request.setId(command.getTaskId());request.setReason(command.getReason());request.setAttachments(command.getAttachments());
        bpmTaskService.rejectTask(actor,request);
        }catch(RuntimeException e){throw commandFailure("审批拒绝",e);}
    }
    private ProjectStockCostAdjustmentDO bind(TaskAction c,Long actor,String decision) {
        require(c!=null && c.getAdjustmentId()!=null && c.getTaskId()!=null,"调整单和真实任务不能为空");
        require(c.getReason()==null || c.getReason().length()<=500,"审批意见不能超过500字");
        ProjectStockCostAdjustmentDO a=mapper.lock(tenant(),c.getAdjustmentId());require(a!=null,"调整单不存在或不属于当前租户");
        Task task=bpmTaskService.validateTask(actor,c.getTaskId());validateTask(a,task,actor);
        require(task.getDelegationState()!=org.flowable.task.api.DelegationState.PENDING && task.getParentTaskId()==null && task.getScopeType()==null,"当前任务不是可完成的原阶段任务");
        boolean warehouse=WAREHOUSE.equals(task.getTaskDefinitionKey());
        require((warehouse?"warehouse_pending":"finance_pending").equals(a.getStatus()),"当前调整单状态与办理阶段不符");
        require(a.getCheckRound()!=null && a.getCheckRound()<Integer.MAX_VALUE,"核对轮次无效或已超出范围");
        Map<String,Object> binding=new LinkedHashMap<>();binding.put("adjustmentId",a.getId().toString());binding.put("processInstanceId",a.getProcessInstanceId());
        binding.put("processDefinitionId",task.getProcessDefinitionId());binding.put("taskId",task.getId());binding.put("taskDefinitionKey",task.getTaskDefinitionKey());
        binding.put("checkRound",String.valueOf(warehouse?a.getCheckRound()+1:a.getCheckRound()));
        if(!warehouse){require(a.getCheckedPriceVersion()!=null,"财务任务缺少核对价格版本");binding.put("checkedPriceVersion",a.getCheckedPriceVersion().toString());}
        binding.put("actor",actor.toString());binding.put("decision",decision);
        Map<String,Object> old=gate.uniqueLog(a.getId(),"stock_cost_task_bind",task.getId(),false);
        require(old==null || old.equals(binding),"同一任务的原绑定不能改写");
        if(old==null)gate.audit(a,actor,"stock_cost_task_bind","绑定本轮成本调整任务",Collections.emptyMap(),binding,c.getReason());
        taskService.setVariableLocal(task.getId(),BINDING,binding);runtimeService.setVariable(a.getProcessInstanceId(),BINDING,binding);
        return a;
    }
    private void validateTask(ProjectStockCostAdjustmentDO a,Task task,Long actor) {
        require(task!=null && actor!=null && actor.toString().equals(task.getAssignee()),"当前操作人不是任务的实际办理人");
        require(String.valueOf(tenant()).equals(task.getTenantId()) && a.getProcessInstanceId().equals(task.getProcessInstanceId()),"审批任务与租户或调整单不符");
        require(WAREHOUSE.equals(task.getTaskDefinitionKey()) || FINANCE.equals(task.getTaskDefinitionKey()),"当前任务不是成本调整业务阶段");
        gate.permit(actor,WAREHOUSE.equals(task.getTaskDefinitionKey())?"check":"finance");
        Map<String,Object> saved=gate.uniqueLog(a.getId(),"stock_cost_submit",null,true);
        require(task.getProcessDefinitionId().equals(saved.get("processDefinitionId")),"审批任务与保存的部署版本不符");
        ProcessInstance pi=runtimeService.createProcessInstanceQuery().processInstanceId(a.getProcessInstanceId()).singleResult();
        require(pi!=null && Objects.equals(pi.getBusinessKey(),PREFIX+a.getId()) && Objects.equals(pi.getProcessDefinitionKey(),a.getProcessDefinitionKey()),"真实流程业务主键或保存流程不符");
    }
    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void beforeApprove(BpmTaskApproveBeforeEvent event) {
        ProjectStockCostAdjustmentDO hint=mapper.findInstance(tenant(),event.getTask().getProcessInstanceId());
        require(hint!=null,"成本调整流程缺少申请绑定");ProjectStockCostAdjustmentDO a=mapper.lock(tenant(),hint.getId());
        Map<String,Object> binding=gate.uniqueLog(a.getId(),"stock_cost_task_bind",event.getTask().getId(),true);
        require("approve".equals(binding.get("decision")) && binding.equals(taskService.getVariableLocal(event.getTask().getId(),BINDING)),"请通过成本调整阶段入口办理，任务绑定不符");
        String prediction="PENDING";
        if(FINANCE.equals(event.getTask().getTaskDefinitionKey())){
            // 普通读仅用于原BPM的下一办理人预测；不能提前取批次锁或代替A2当前读。
            ProjectStockBatchDO batch=mapper.readBatch(tenant(),a.getBatchId());
            require(batch!=null && a.getCheckedPriceVersion()!=null && a.getCheckedUnitPrice()!=null && batch.getEffectiveUnitPrice()!=null,"财务流程预测缺少有效批次核对依据");
            prediction=Objects.equals(a.getCheckedPriceVersion(),batch.getPriceVersion()) && a.getCheckedUnitPrice().compareTo(batch.getEffectiveUnitPrice())==0?"POSTED":"RECHECK_REQUIRED";
        }
        event.getAuthoritativeVariables().put(BINDING,binding);event.getAuthoritativeVariables().put(RESULT,prediction);
        event.getAuthoritativeVariables().put("stockCostAdjustmentId",a.getId().toString());
        event.getAuthoritativeVariables().put(PROCESS_INSTANCE_VARIABLE_STATUS,1);
    }
    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void onTaskCompleted(BpmTaskCompletedEvent event) {
        ProjectStockCostAdjustmentDO hint=mapper.findInstance(tenant(),event.getProcessInstanceId());require(hint!=null,"成本调整完成任务缺少申请绑定");
        ProjectStockCostAdjustmentDO a=mapper.lock(tenant(),hint.getId());
        Map<String,Object> binding=gate.uniqueLog(a.getId(),"stock_cost_task_bind",event.getTaskId(),true);
        require(event.getProcessDefinitionKey().equals(a.getProcessDefinitionKey()) && event.getProcessDefinitionId().equals(binding.get("processDefinitionId"))
                && event.getTaskDefinitionKey().equals(binding.get("taskDefinitionKey")) && "approve".equals(binding.get("decision")),"完成事件与原任务绑定不符");
        int round=Integer.parseInt((String)binding.get("checkRound"));boolean warehouse=WAREHOUSE.equals(event.getTaskDefinitionKey());
        Map<String,Object> done=gate.uniqueLog(a.getId(),"stock_cost_task_complete",event.getTaskId(),false);
        if(done!=null){require(a.getCheckRound()==round,"旧核对轮次不能覆盖当前申请");return;}
        Task task=taskService.createTaskQuery().taskId(event.getTaskId()).singleResult();
        Object operator=runtimeService.getVariable(event.getProcessInstanceId(),PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID);
        require(operator!=null,"自动办理缺少本次实际操作人，不能核对或入账");Long actor;
        try{actor=Long.valueOf(operator.toString());}catch(NumberFormatException e){throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,"库存成本调整流程失败：实际操作人无效");}
        require(actor.toString().equals(binding.get("actor")) && binding.equals(taskService.getVariableLocal(event.getTaskId(),BINDING)),"本次实际操作人与任务绑定不符");
        validateTask(a,task,actor);
        Map<String,Object> before=snapshot(a);String result;
        if(warehouse){
            require("warehouse_pending".equals(a.getStatus()) && a.getCheckRound()+1==round,"仓库任务核对轮次已过期");
            ProjectStockBatchDO batch=mapper.lockBatch(tenant(),a.getBatchId());require(batch!=null && Objects.equals(batch.getWarehouseId(),a.getWarehouseId()),"核对批次不存在或仓库不符");
            a.setCheckRound(round);a.setCheckedPriceVersion(batch.getPriceVersion());a.setCheckedUnitPrice(batch.getEffectiveUnitPrice());a.setCheckerUserId(actor);a.setCheckTime(LocalDateTime.now());a.setStatus("finance_pending");a.setDecisionReason(null);a.setUpdater(actor.toString());
            a.setCheckedGrossUnitPrice(ProjectStockCostAdjustmentCalculator.grossPrice(batch));
            a.setCheckedTaxRate(batch.getEffectiveTaxRate());
            a.setCheckedNetUnitPrice(batch.getEffectiveNetUnitPrice());
            require(mapper.saveWarehouseCheck(tenant(),a)==1,"仓库核对保存失败");a=mapper.lock(tenant(),a.getId());result="CHECKED";
        }else{
            require(a.getCheckRound()==round && Objects.equals(String.valueOf(a.getCheckedPriceVersion()),binding.get("checkedPriceVersion")),"财务任务核对轮次或版本已过期");
            Object prediction=runtimeService.getVariable(a.getProcessInstanceId(),RESULT);
            ProjectStockCostAdjustmentPostingDTO.Result posted=postingService.postInTransaction(ProjectStockCostAdjustmentPostingDTO.Command.builder().adjustmentId(a.getId())
                    .checkRound(round).checkedPriceVersion(a.getCheckedPriceVersion()).processInstanceId(a.getProcessInstanceId()).operatorUserId(actor).build());
            result=posted==ProjectStockCostAdjustmentPostingDTO.Result.RECHECK_REQUIRED?"RECHECK_REQUIRED":"POSTED";
            require(result.equals(prediction),"批次价格在流程预测后已变化，本次审批已回滚，请刷新后重试");
            runtimeService.setVariable(a.getProcessInstanceId(),RESULT,result);a=mapper.lock(tenant(),a.getId());
        }
        Map<String,Object> after=snapshot(a);after.put("binding",binding);after.put("taskId",event.getTaskId());after.put("result",result);
        gate.audit(a,actor,"stock_cost_task_complete",warehouse?"完成本轮仓库核对":"完成本轮财务处理",before,after,a.getReason());
    }
    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void onProcessResult(BpmProcessInstanceStatusEvent event) {
        ProjectStockCostAdjustmentDO hint=mapper.findInstance(tenant(),event.getId());require(hint!=null,"成本调整结果缺少申请绑定");
        ProjectStockCostAdjustmentDO a=mapper.lock(tenant(),hint.getId());
        require((PREFIX+a.getId()).equals(event.getBusinessKey()) && Objects.equals(a.getProcessDefinitionKey(),event.getProcessDefinitionKey()),"结果事件与保存申请流程不符");
        Long actor=event.getOperatorUserId();require(actor!=null && actor>0,"审批结果缺少实际操作人");
        if(Integer.valueOf(2).equals(event.getStatus())){require("posted".equals(a.getStatus()) && Objects.equals(a.getFinanceUserId(),actor),"流程不能在财务入账前结束");return;}
        require(Integer.valueOf(3).equals(event.getStatus()),"当前成本调整不支持该流程终态");
        if("rejected".equals(a.getStatus()))return;
        require("warehouse_pending".equals(a.getStatus()) || "finance_pending".equals(a.getStatus()),"当前状态不能覆盖为拒绝");
        Object active=runtimeService.getVariable(a.getProcessInstanceId(),BINDING);require(active instanceof Map,"拒绝缺少本次阶段任务绑定");
        Map<String,Object> bind=(Map<String,Object>)active;
        require(bind.equals(gate.uniqueLog(a.getId(),"stock_cost_task_bind",(String)bind.get("taskId"),true)) && "reject".equals(bind.get("decision")) && actor.toString().equals(bind.get("actor")),"拒绝结果与真实操作人绑定不符");
        boolean warehouse="warehouse_pending".equals(a.getStatus());
        require((warehouse?WAREHOUSE:FINANCE).equals(bind.get("taskDefinitionKey")) && Integer.parseInt((String)bind.get("checkRound"))==(warehouse?a.getCheckRound()+1:a.getCheckRound()),"拒绝任务阶段或轮次已过期");
        HistoricTaskInstance task=historyService.createHistoricTaskInstanceQuery().taskId((String)bind.get("taskId")).singleResult();
        require(task!=null && actor.toString().equals(task.getAssignee()) && a.getProcessInstanceId().equals(task.getProcessInstanceId()),"拒绝任务的实际办理人不符");
        gate.permit(actor,warehouse?"check":"finance");Map<String,Object> before=snapshot(a);
        require(event.getOriginalReason()!=null && !event.getOriginalReason().trim().isEmpty() && event.getOriginalReason().length()<=500,"拒绝原因无效");
        a.setStatus("rejected");a.setDecisionReason(event.getOriginalReason());a.setUpdater(actor.toString());require(mapper.updateById(a)==1,"拒绝状态保存失败");
        Map<String,Object> after=snapshot(a);after.put("binding",bind);after.put("taskId",bind.get("taskId"));gate.audit(a,actor,"stock_cost_reject","拒绝成本调整申请",before,after,event.getOriginalReason());
    }
}
