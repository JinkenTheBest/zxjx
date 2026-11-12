package cn.iocoder.yudao.module.project.service.purchase;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.bpm.api.event.BpmModelValidationEvent;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskApproveBeforeEvent;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmTaskCandidateStrategyEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

/** 采购流程与采购权限节点的确定性前置校验，不授予或改变任务办理权。 */
@Service
@Slf4j
public class ProjectPurchaseProcessGate {
    @Resource private RepositoryService repositoryService;
    @Resource private BpmTaskCandidateInvoker taskCandidateInvoker;
    @Resource private PermissionApi permissionApi;
    @Resource private RoleApi roleApi;
    @Resource private AdminUserApi adminUserApi;
    @Resource private ProjectObjectDefMapper objectDefMapper;
    @Resource private ProjectPlanApprovalMapper planApprovalMapper;
    @Resource private ProjectPlanPurchaseItemService purchaseItemService;

    public void validateBinding(ProjectObjectDefDO binding) {
        if (!ProjectPlanApprovalServiceImpl.PROCESS_KEY.equals(binding.getObjectCode())) return;
        if (!Boolean.TRUE.equals(binding.getEnableProcess())) return;
        ProcessDefinition definition = requireDefinition(binding.getDefaultProcessKey(), "采购流程保存");
        validateModel(repositoryService.getBpmnModel(definition.getId()), null, definition.getId(),
                Collections.emptyMap(), true, "采购流程保存");
    }

    public void validateSubmit(Long startUserId, BpmProcessInstanceCreateReqDTO request) {
        ProcessDefinition definition = requireDefinition(request.getProcessDefinitionKey(), "采购申请发起");
        Map<String, Object> variables = new HashMap<>(request.getVariables());
        variables.put(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_START_USER_SELECT_ASSIGNEES,
                request.getStartUserSelectAssignees());
        validateModel(repositoryService.getBpmnModel(definition.getId()), startUserId, definition.getId(),
                variables, false, "采购申请发起");
    }

    @EventListener
    public void validateModelChange(BpmModelValidationEvent event) {
        FlowableUtils.execute(event.getTenantId(), () -> {
            ProjectObjectDefDO binding = objectDefMapper.selectByObjectCode(ProjectPlanApprovalServiceImpl.PROCESS_KEY);
            String key = binding == null ? ProjectPlanApprovalServiceImpl.PROCESS_KEY
                    : Boolean.TRUE.equals(binding.getEnableProcess()) ? binding.getDefaultProcessKey() : null;
            if (key != null && key.equals(event.getProcessDefinitionKey())) {
                validateModel(BpmnModelUtils.getBpmnModel(event.getBpmnXml()), null, null,
                        Collections.emptyMap(), true, "采购流程保存或发布");
            }
        });
    }

    @EventListener
    public void validateTaskApproval(BpmTaskApproveBeforeEvent event) {
        FlowableUtils.execute(event.getTask().getTenantId(), () -> {
            ProjectPlanApprovalDO plan = planApprovalMapper.selectByProcessInstanceId(event.getTask().getProcessInstanceId());
            if (plan == null) plan = findStartingPurchase(event);
            if (plan == null || !ProjectPlanPurchaseItemService.isPurchase(plan.getPlanType())) return;
            // 在 BPM 写引擎状态前锁申请，与定价保持同一 plan -> engine 锁序。
            plan = planApprovalMapper.selectByIdForUpdate(plan.getId());
            if (plan == null) throw invalid("采购节点审批", "采购申请不存在");
            if (isPurchaseTask(event.getTask(), event.getInstance())) {
                purchaseItemService.validateLockedPricing(plan.getId(), plan.getAmount());
            }
            // 当前节点及后续采购审批均使用锁后金额，禁止客户端或审批锁前快照改写。
            event.getAuthoritativeVariables().put("amount", plan.getAmount());
        });
    }

    public boolean isPurchaseTask(Task task, ProcessInstance instance) {
        BpmnModel model = repositoryService.getBpmnModel(task.getProcessDefinitionId());
        if (model == null) throw invalid("采购节点权限校验", "流程定义不存在");
        org.flowable.bpmn.model.FlowElement element = BpmnModelUtils.getFlowElementById(model, task.getTaskDefinitionKey());
        if (!(element instanceof UserTask)) throw invalid("采购节点权限校验", "当前审批节点不存在");
        return isPurchaseNode(model, (UserTask) element, Long.valueOf(instance.getStartUserId()),
                task.getProcessDefinitionId(), instance.getProcessVariables(), false);
    }

    public boolean isPurchaseUser(Long userId) {
        if (userId == null) return false;
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (user == null || !CommonStatusEnum.ENABLE.getStatus().equals(user.getStatus())) return false;
        Set<Long> roleIds = permissionApi.getUserRoleIdListByUserId(userId);
        if (roleIds == null || roleIds.isEmpty()) return false;
        return roleApi.getRoleList(roleIds).stream().anyMatch(role -> "project_purchase".equals(role.getCode())
                && CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
    }

    // 发起阶段若尚未回写实例 ID，仅以联合业务标识关联草稿申请。
    private ProjectPlanApprovalDO findStartingPurchase(BpmTaskApproveBeforeEvent event) {
        Map<String, Object> variables = event.getInstance().getProcessVariables();
        String businessKey = event.getInstance().getBusinessKey();
        if (variables == null || businessKey == null
                || !businessKey.equals(String.valueOf(variables.get("planApprovalId")))
                || !ProjectPlanPurchaseItemService.isPurchase(String.valueOf(variables.get("planType")))) return null;
        ProjectObjectDefDO binding = objectDefMapper.selectByObjectCode(ProjectPlanApprovalServiceImpl.PROCESS_KEY);
        String key = binding == null ? ProjectPlanApprovalServiceImpl.PROCESS_KEY
                : Boolean.TRUE.equals(binding.getEnableProcess()) ? binding.getDefaultProcessKey() : null;
        ProcessDefinition definition = repositoryService.getProcessDefinition(event.getTask().getProcessDefinitionId());
        if (definition == null || !Objects.equals(key, definition.getKey())) return null;
        if (!businessKey.matches("[0-9]{1,19}")) return null;
        Long planId;
        try {
            planId = Long.valueOf(businessKey);
        } catch (NumberFormatException invalidBusinessKey) {
            return null; // 超过 Long 范围的外部流程业务键不能关联本领域申请。
        }
        ProjectPlanApprovalDO plan = planApprovalMapper.selectById(planId);
        return plan != null && ProjectPlanPurchaseItemService.isPurchase(plan.getPlanType())
                && ProjectApprovalStatusEnum.DRAFT.getStatus().equals(plan.getStatus())
                && StrUtil.isBlank(plan.getProcessInstanceId()) ? plan : null;
    }

    void validateModel(BpmnModel model, Long startUserId, String definitionId, Map<String, Object> variables,
                       boolean preview, String businessNode) {
        if (model == null) throw invalid(businessNode, "流程定义不存在");
        for (UserTask node : BpmnModelUtils.getBpmnModelElements(model, UserTask.class)) {
            if (isPurchaseNode(model, node, startUserId, definitionId, variables, preview)) return;
        }
        throw invalid(businessNode, "流程缺少具备采购权限的节点，请配置至少一名启用的采购角色人员");
    }

    private boolean isPurchaseNode(BpmnModel model, UserTask node, Long startUserId, String definitionId,
                                   Map<String, Object> variables, boolean preview) {
        Integer strategy = BpmnModelUtils.parseCandidateStrategy(node);
        if (strategy == null || (preview && !isStaticStrategy(strategy))) return false;
        Set<Long> users = taskCandidateInvoker.calculateUsersByActivity(model, node.getId(), startUserId,
                definitionId, variables == null ? Collections.emptyMap() : variables, preview);
        for (Long userId : users) {
            if (isPurchaseUser(userId)) return true;
        }
        return false;
    }

    private boolean isStaticStrategy(Integer strategy) {
        return Arrays.asList(BpmTaskCandidateStrategyEnum.ROLE, BpmTaskCandidateStrategyEnum.DEPT_MEMBER,
                BpmTaskCandidateStrategyEnum.DEPT_LEADER, BpmTaskCandidateStrategyEnum.MULTI_DEPT_LEADER_MULTI,
                BpmTaskCandidateStrategyEnum.POST,
                BpmTaskCandidateStrategyEnum.USER, BpmTaskCandidateStrategyEnum.USER_GROUP)
                .stream().anyMatch(value -> value.getStrategy().equals(strategy));
    }

    private ProcessDefinition requireDefinition(String key, String businessNode) {
        if (StrUtil.isBlank(key)) throw invalid(businessNode, "未配置采购审批流程");
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery().processDefinitionKey(key)
                .processDefinitionTenantId(FlowableUtils.getTenantId()).latestVersion().singleResult();
        if (definition == null || definition.isSuspended()) throw invalid(businessNode, "采购审批流程未发布或已停用");
        return definition;
    }

    private RuntimeException invalid(String businessNode, String reason) {
        log.warn("{}失败：{}", businessNode, reason);
        return exception0(BAD_REQUEST.getCode(), businessNode + "失败：" + reason);
    }
}

