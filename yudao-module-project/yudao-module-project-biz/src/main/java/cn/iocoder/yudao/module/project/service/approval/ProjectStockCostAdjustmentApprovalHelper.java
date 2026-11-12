package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.service.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.*;
import cn.iocoder.yudao.module.bpm.service.task.*;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.*;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.math.BigDecimal;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentQueryService.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.PREFIX;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.WAREHOUSE;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.FINANCE;

/** 新类型审批查询与动作适配；写动作全部交B1真实同事务入口。 */
@Service
public class ProjectStockCostAdjustmentApprovalHelper {
    @Resource private ProjectStockCostAdjustmentQueryService queryService;
    @Resource private ProjectStockCostAdjustmentProcessService processService;
    @Resource private BpmTaskService bpmTaskService;
    @Resource private BpmProcessInstanceService bpmProcessInstanceService;
    @Resource private ProjectApplicationProcessConfigService processConfig;
    @Resource private ProjectStockCostAdjustmentProcessGate processGate;
    public Detail submitPreview(Long id,Long actor){
        queryService.permit(actor,"submit");Detail detail=queryService.get(id,actor);
        require("draft".equals(detail.getStatus()) && detail.isCanSubmit(),"仅可提交的草稿允许预览审批流程");
        String definitionId=processGate.definition(processConfig.getStockCostAdjustmentProcessKey()).getId();
        BpmApprovalDetailReqVO request=new BpmApprovalDetailReqVO();request.setProcessDefinitionId(definitionId);
        Map<String,Object> variables=new HashMap<>();variables.put("stockCostAdjustmentId",id);variables.put("stockCostPostingResult","PENDING");request.setProcessVariables(variables);
        detail.setApprovalDetail(bpmProcessInstanceService.getApprovalDetail(actor,request));require(detail.getApprovalDetail()!=null,"审批流程预览读取失败，请核对配置");return detail;
    }
    public Detail nextApprovalNodes(Long id,String taskId,Long actor){
        require(taskId!=null && !taskId.trim().isEmpty(),"审批任务编号不能为空");Detail detail=detail(id,actor,taskId);
        require(detail.getTask()!=null && detail.getTask().isCanApprove() && taskId.equals(detail.getTask().getTaskId()),"当前用户不是该阶段的实际办理人或没有办理权限");
        boolean finance=FINANCE.equals(detail.getTask().getTaskDefinitionKey());boolean recheck=false;
        if(finance){require(detail.getCheckedPriceVersion()!=null && detail.getCheckedUnitPrice()!=null,"原仓库核对价格或版本缺失");
            recheck=!Objects.equals(detail.getCurrentPriceVersion(),detail.getCheckedPriceVersion())
                    || new BigDecimal(detail.getCurrentUnitPrice()).compareTo(new BigDecimal(detail.getCheckedUnitPrice()))!=0;}
        BpmApprovalDetailReqVO req=new BpmApprovalDetailReqVO();req.setTaskId(taskId);req.setProcessInstanceId(detail.getProcessInstanceId());
        req.setProcessVariables(Collections.singletonMap("stockCostPostingResult",finance?(recheck?"RECHECK_REQUIRED":"POSTED"):"PENDING"));
        List<cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO.ActivityNode> nodes=bpmProcessInstanceService.getNextApprovalNodes(actor,req);
        require(nodes!=null,"下一审批节点读取失败，请刷新后重试");String expected=finance?(recheck?WAREHOUSE:null):FINANCE;
        require(expected==null?nodes.isEmpty():nodes.size()==1 && expected.equals(nodes.get(0).getId()),"下一审批节点与成本调整阶段不一致，请刷新后重试");
        detail.setNextApprovalNodes(nodes);return detail;
    }
    public List<String> getProcessKeys(){return queryService.processKeys(SecurityFrameworkUtils.getLoginUserId());}
    public ProjectApprovalTaskRespVO buildSummary(String instance){
        ProjectStockCostAdjustmentDO a=queryService.findInstance(instance,SecurityFrameworkUtils.getLoginUserId());if(a==null)return null;
        return new ProjectApprovalTaskRespVO().setApplicationType("stock_cost_adjustment").setApplicationId(a.getId()).setApplicationNo(a.getAdjustmentNo())
                .setApplicantUserId(a.getApplicantUserId()).setApprovalStatus(a.getStatus()).setProcessInstanceId(a.getProcessInstanceId());
    }
    public Detail detail(Long id,Long actor,String requestedTask){
        Detail detail=queryService.get(id,actor);if(detail.getProcessInstanceId()==null)return detail;
        HistoricProcessInstance instance=bpmProcessInstanceService.getHistoricProcessInstance(detail.getProcessInstanceId());
        require(instance!=null && Objects.equals(String.valueOf(tenant()),instance.getTenantId()) && Objects.equals(PREFIX+id,instance.getBusinessKey())
                && Objects.equals(detail.getProcessDefinitionKey(),instance.getProcessDefinitionKey()),"申请与真实流程实例、租户或业务主键不一致");
        List<Task> running=bpmTaskService.getRunningTaskListByProcessInstanceId(detail.getProcessInstanceId(),true,null);
        List<Task> own=new ArrayList<>();for(Task task:running)if(String.valueOf(actor).equals(task.getAssignee()) && Objects.equals(String.valueOf(tenant()),task.getTenantId()))own.add(task);
        if(requestedTask!=null && own.stream().noneMatch(t->requestedTask.equals(t.getId()))){
            require(bpmTaskService.getTaskListByProcessInstanceId(detail.getProcessInstanceId(),true).stream().anyMatch(t->requestedTask.equals(t.getId())
                    && Objects.equals(detail.getProcessInstanceId(),t.getProcessInstanceId()) && String.valueOf(actor).equals(t.getAssignee())
                    && Objects.equals(String.valueOf(tenant()),t.getTenantId()) && t.getEndTime()!=null),"任务不属于当前申请或当前用户");
            // 已办轮次只读；本人即使已有新待办，也不能把新任务资格带入旧轮次详情。
            loadReadonlyApproval(detail,actor);
            return detail;
        }
        require(own.size()<=1,"当前申请存在重复办理任务");
        if(!own.isEmpty()){
            Task task=own.get(0);require(requestedTask==null || requestedTask.equals(task.getId()),"任务不属于当前申请或当前用户");
            boolean warehouse=WAREHOUSE.equals(task.getTaskDefinitionKey()) && "warehouse_pending".equals(detail.getStatus());
            boolean finance=FINANCE.equals(task.getTaskDefinitionKey()) && "finance_pending".equals(detail.getStatus());
            boolean allowed=(warehouse && queryService.allowed(actor,"check")) || (finance && queryService.allowed(actor,"finance"));
            TaskInfo info=new TaskInfo();info.setTaskId(task.getId());info.setTaskName(task.getName());info.setTaskDefinitionKey(task.getTaskDefinitionKey());info.setCanApprove(allowed);info.setCanReject(allowed);detail.setTask(info);
            BpmApprovalDetailReqVO req=new BpmApprovalDetailReqVO();req.setProcessInstanceId(detail.getProcessInstanceId());req.setTaskId(task.getId());detail.setApprovalDetail(bpmProcessInstanceService.getApprovalDetail(actor,req));
            require(detail.getApprovalDetail()!=null,"审批任务详情读取失败，请刷新后重试");
        }else{
            loadReadonlyApproval(detail,actor);
        }
        return detail;
    }
    private void loadReadonlyApproval(Detail detail,Long actor){
        // 仅在单据查看权限、租户及业务实例绑定校验通过后调用；展示节点不授予办理资格。
        BpmApprovalDetailReqVO request=new BpmApprovalDetailReqVO();request.setProcessInstanceId(detail.getProcessInstanceId());
        detail.setApprovalDetail(bpmProcessInstanceService.getApprovalDetail(actor,request));
        require(detail.getApprovalDetail()!=null,"审批任务详情读取失败，请刷新后重试");
        detail.getApprovalDetail().setTodoTask(null);
    }
    public ProjectApprovalTaskDetailRespVO getDetail(Long actor,ProjectApprovalTaskRespVO summary,String task){
        Detail detail=detail(summary.getApplicationId(),actor,task);
        return new ProjectApprovalTaskDetailRespVO().setApplication(summary).setStockCostAdjustment(detail).setApprovalDetail(detail.getApprovalDetail())
                .setVersionChain(Collections.emptyList()).setMaterialItems(Collections.emptyList()).setPurchaseItems(Collections.emptyList());
    }
    public void approve(Long actor,Task task,BpmTaskApproveReqVO req){
        require(req.getVariables()==null || req.getVariables().isEmpty(),"客户端不能设置成本调整事实或审批变量");
        ProjectStockCostAdjustmentCommandDTO.TaskAction command=action(actor,task,req.getReason());command.setSignPicUrl(req.getSignPicUrl());command.setNextAssignees(req.getNextAssignees());command.setAttachments(req.getAttachments());processService.approve(command,actor);
    }
    public void reject(Long actor,Task task,BpmTaskRejectReqVO req){processService.reject(action(actor,task,req.getReason()),actor);}
    private ProjectStockCostAdjustmentCommandDTO.TaskAction action(Long actor,Task task,String reason){
        ProjectStockCostAdjustmentDO a=queryService.findInstance(task.getProcessInstanceId(),actor);require(a!=null,"调整申请不存在或无权访问");
        ProjectStockCostAdjustmentCommandDTO.TaskAction c=new ProjectStockCostAdjustmentCommandDTO.TaskAction();c.setAdjustmentId(a.getId());c.setTaskId(task.getId());c.setReason(reason);return c;
    }
}
