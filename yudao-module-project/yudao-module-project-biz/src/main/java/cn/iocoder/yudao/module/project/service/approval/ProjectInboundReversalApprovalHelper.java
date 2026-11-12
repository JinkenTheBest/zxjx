package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailReqVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectInboundReversalDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectInboundReversalMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectInboundReversalQueryService;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import static cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectInboundReversalDO.BUSINESS_PREFIX;
import static cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterService.APPLICATION_TYPE_INBOUND_REVERSAL;
import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants.*;

/** 新业务独立组装与授权；既有审批中心只保留分派，不扩展旧版本链、AI或项目菜单规则。 */
@Service
@Slf4j
public class ProjectInboundReversalApprovalHelper {
    private static final Set<String> PROTECTED_VARIABLES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "reversalId", "sourceType", "sourceDocumentId", "sourceNo", "warehouseId", "projectId",
            "approvalStatus", "processInstanceId", "reason", "applicantUserId",
            PROCESS_INSTANCE_VARIABLE_STATUS, PROCESS_INSTANCE_VARIABLE_REASON,
            PROCESS_INSTANCE_VARIABLE_ORIGINAL_REASON, PROCESS_INSTANCE_VARIABLE_OPERATOR_USER_ID,
            PROCESS_INSTANCE_VARIABLE_START_USER_ID, TASK_VARIABLE_STATUS, TASK_VARIABLE_REASON)));

    @Resource private ProjectInboundReversalMapper reversalMapper;
    @Resource private ProjectInboundReversalQueryService queryService;
    @Resource private BpmTaskService bpmTaskService;
    @Resource private BpmProcessInstanceService bpmProcessInstanceService;

    public List<String> getProcessKeys() {
        // 只读保存过的绑定，不调用要求启用的提交配置；改绑、停用或移除配置均不丢待办和历史。
        return reversalMapper.savedProcessKeys(tenant());
    }

    public ProjectApprovalTaskRespVO buildSummary(String instanceId) {
        ProjectInboundReversalDO application = reversalMapper.findByProcessInstance(tenant(), instanceId);
        if (application == null) return null;
        return new ProjectApprovalTaskRespVO().setApplicationType(APPLICATION_TYPE_INBOUND_REVERSAL)
                .setApplicationId(application.getId()).setApplicationNo(application.getSourceNo())
                .setProjectId(application.getProjectId()).setApplicantUserId(application.getApplicantUserId())
                .setApprovalStatus(application.getApprovalStatus()).setProcessInstanceId(application.getProcessInstanceId());
    }

    public ProjectApprovalTaskDetailRespVO getDetail(Long userId, ProjectApprovalTaskRespVO summary, String taskId) {
        ProjectInboundReversalDO application = requireApplication(summary.getProcessInstanceId());
        validateBinding(application);
        require(userId != null, "当前登录人缺失");
        List<HistoricTaskInstance> tasks = bpmTaskService.getTaskListByProcessInstanceId(application.getProcessInstanceId(), true);
        boolean participant = tasks.stream().anyMatch(task -> userId.toString().equals(task.getAssignee()));
        require(participant, "当前用户没有该冲销申请的待办或已办任务，不能查看");
        require(taskId == null || taskId.trim().isEmpty() || tasks.stream().anyMatch(task -> taskId.equals(task.getId())
                && userId.toString().equals(task.getAssignee())), "任务不属于当前申请或当前用户");
        BpmApprovalDetailReqVO request = new BpmApprovalDetailReqVO();
        request.setProcessInstanceId(application.getProcessInstanceId());
        request.setTaskId(taskId);
        return new ProjectApprovalTaskDetailRespVO().setApplication(summary)
                .setInboundReversal(queryService.assembleAuthorizedDetail(application))
                .setApprovalDetail(bpmProcessInstanceService.getApprovalDetail(userId, request))
                .setVersionChain(Collections.emptyList()).setMaterialItems(Collections.emptyList())
                .setPurchaseItems(Collections.emptyList());
    }

    public void validateAction(Long userId, Task task, Map<String, Object> variables) {
        ProjectInboundReversalDO application = requireApplication(task.getProcessInstanceId());
        validateBinding(application);
        // validateTask 对未指派任务放行；数量冲销人工入口只允许实际当前办理人。
        require(userId != null && userId.toString().equals(task.getAssignee()), "当前用户不是该冲销任务的实际办理人");
        require(Objects.equals(String.valueOf(tenant()), task.getTenantId()), "审批任务不属于当前租户");
        if (variables != null) {
            for (String key : variables.keySet()) require(!PROTECTED_VARIABLES.contains(key), "客户端不能设置冲销事实或审批状态、审计变量：" + key);
        }
    }

    private ProjectInboundReversalDO requireApplication(String instanceId) {
        ProjectInboundReversalDO application = reversalMapper.findByProcessInstance(tenant(), instanceId);
        require(application != null, "申请不存在或不属于当前租户");
        return application;
    }

    private void validateBinding(ProjectInboundReversalDO application) {
        HistoricProcessInstance instance = bpmProcessInstanceService.getHistoricProcessInstance(application.getProcessInstanceId());
        require(instance != null && Objects.equals(String.valueOf(tenant()), instance.getTenantId())
                && Objects.equals(BUSINESS_PREFIX + application.getId(), instance.getBusinessKey())
                && Objects.equals(application.getProcessDefinitionKey(), instance.getProcessDefinitionKey()), "申请与真实流程实例、租户或业务主键不一致");
    }

    private Long tenant() {
        Long tenant = TenantContextHolder.getTenantId(); require(tenant != null && tenant >= 0, "当前租户信息缺失"); return tenant;
    }
    private void require(boolean valid, String reason) {
        if (!valid) {
            log.warn("入库数量冲销审批失败：{}", reason);
            throw new ServiceException(400, "入库数量冲销审批失败：" + reason);
        }
    }
}
