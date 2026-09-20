package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.DateUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRespVO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskStatusEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalApplicationVersionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.APPLICATION_PROCESS_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_REASON_TOO_LONG;

@Service
@Validated
public class ProjectApprovalCenterServiceImpl implements ProjectApprovalCenterService {

    private static final Comparator<HistoricTaskInstance> DONE_TASK_COMPARATOR = Comparator
            .comparing(HistoricTaskInstance::getEndTime, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(HistoricTaskInstance::getCreateTime, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(HistoricTaskInstance::getId, Comparator.nullsFirst(Comparator.naturalOrder()));

    @Resource
    private BpmTaskService bpmTaskService;
    @Resource
    private BpmProcessInstanceService bpmProcessInstanceService;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Resource
    private ProjectPlanPurchaseItemService purchaseItemService;
    @Resource
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Resource
    private ProjectMaterialRequisitionService materialRequisitionService;
    @Resource
    private ProjectMaterialRequisitionResponseAssembler materialResponseAssembler;

    @Override
    public PageResult<ProjectApprovalTaskRespVO> getTodoTaskPage(Long userId, ProjectApprovalTaskPageReqVO pageReqVO) {
        List<ProjectApprovalTaskRespVO> list = new ArrayList<>();
        Set<String> taskIds = new HashSet<>();
        for (String applicationType : getApplicationTypes(pageReqVO.getApplicationType())) {
            ProjectApprovalTaskPageReqVO bpmReqVO = buildBpmPageReqVO(pageReqVO, getProcessKey(applicationType));
            // 先完整过滤本人待办，再统一分页，避免撤回任务造成空页和总数虚高。
            bpmReqVO.setPageSize(Integer.MAX_VALUE);
            PageResult<Task> pageResult = bpmTaskService.getTaskTodoPage(userId, bpmReqVO);
            if (CollUtil.isEmpty(pageResult.getList())) {
                continue;
            }
            for (Task task : pageResult.getList()) {
                // 不同业务可复用同一流程；同一个待办任务只参与一次统计和分页。
                if (!taskIds.add(task.getId())) {
                    continue;
                }
                ProjectApprovalTaskRespVO taskRespVO = buildBusinessSummary(task.getProcessInstanceId());
                if (taskRespVO == null || ProjectApprovalStatusEnum.WITHDRAWN.getStatus()
                        .equals(taskRespVO.getApprovalStatus())) {
                    continue;
                }
                if (StrUtil.isNotBlank(pageReqVO.getApplicationType())
                        && !pageReqVO.getApplicationType().equals(taskRespVO.getApplicationType())) {
                    continue;
                }
                fillTodoTask(taskRespVO, task);
                list.add(taskRespVO);
            }
        }
        return pageResult(list, list.size(), pageReqVO);
    }

    @Override
    public PageResult<ProjectApprovalTaskRespVO> getDoneTaskPage(Long userId, ProjectApprovalTaskPageReqVO pageReqVO) {
        Map<String, HistoricTaskInstance> latestTaskMap = new HashMap<>();
        for (String applicationType : getApplicationTypes(pageReqVO.getApplicationType())) {
            ProjectApprovalTaskPageReqVO bpmReqVO = buildBpmDonePageReqVO(pageReqVO, getProcessKey(applicationType));
            PageResult<HistoricTaskInstance> pageResult = bpmTaskService.getTaskDonePage(userId, bpmReqVO);
            if (CollUtil.isEmpty(pageResult.getList())) {
                continue;
            }
            for (HistoricTaskInstance task : pageResult.getList()) {
                if (StrUtil.isBlank(task.getProcessInstanceId())) {
                    continue;
                }
                // 撤回只移除未处理而被取消的节点；须在去重前过滤，保留同流程更早的真实处理记录。
                if (BpmTaskStatusEnum.isCancelStatus(FlowableUtils.getTaskStatus(task))) {
                    ProjectApprovalTaskRespVO application = buildBusinessSummary(task.getProcessInstanceId());
                    if (application != null && ProjectApprovalStatusEnum.WITHDRAWN.getStatus()
                            .equals(application.getApprovalStatus())) {
                        continue;
                    }
                }
                latestTaskMap.merge(task.getProcessInstanceId(), task,
                        (current, candidate) -> DONE_TASK_COMPARATOR.compare(current, candidate) >= 0
                                ? current : candidate);
            }
        }

        List<ProjectApprovalTaskRespVO> list = new ArrayList<>();
        for (HistoricTaskInstance task : latestTaskMap.values()) {
            ProjectApprovalTaskRespVO taskRespVO = buildBusinessSummary(task.getProcessInstanceId());
            if (taskRespVO == null) {
                continue;
            }
            fillDoneTask(taskRespVO, task);
            list.add(taskRespVO);
        }
        list.sort(Comparator.comparing(ProjectApprovalTaskRespVO::getEndTime,
                Comparator.nullsLast(Comparator.naturalOrder())).reversed());
        int fromIndex = Math.min((pageReqVO.getPageNo() - 1) * pageReqVO.getPageSize(), list.size());
        int toIndex = Math.min(fromIndex + pageReqVO.getPageSize(), list.size());
        return new PageResult<>(new ArrayList<>(list.subList(fromIndex, toIndex)), (long) list.size());
    }

    @Override
    public ProjectApprovalTaskDetailRespVO getTaskDetail(Long userId, String processInstanceId, String taskId) {
        ProjectApprovalTaskRespVO application = validateBusinessSummary(processInstanceId);
        BpmApprovalDetailReqVO reqVO = new BpmApprovalDetailReqVO();
        reqVO.setProcessInstanceId(processInstanceId);
        reqVO.setTaskId(taskId);
        BpmApprovalDetailRespVO approvalDetail = bpmProcessInstanceService.getApprovalDetail(userId, reqVO);
        ProjectAiResultRespVO aiResult = buildAiResult(application);
        application.setAiRiskLevel(aiResult == null ? null : aiResult.getRiskLevel());
        return new ProjectApprovalTaskDetailRespVO()
                .setApplication(application)
                .setApprovalDetail(approvalDetail)
                .setHistoryTasks(buildHistoryTasks(processInstanceId))
                .setVersionChain(buildVersionChain(application))
                .setAiResult(aiResult)
                .setMaterialItems(buildMaterialItems(application))
                .setPurchaseItems(APPLICATION_TYPE_PLAN_APPROVAL.equals(application.getApplicationType())
                        ? purchaseItemService.getItems(application.getApplicationId()) : Collections.emptyList());
    }

    private List<ProjectMaterialRequisitionRespVO.Item> buildMaterialItems(ProjectApprovalTaskRespVO application) {
        if (!APPLICATION_TYPE_MATERIAL_REQUISITION.equals(application.getApplicationType())) {
            return Collections.emptyList();
        }
        ProjectMaterialRequisitionRespVO response = BeanUtils.toBean(
                materialRequisitionService.validateMaterialRequisition(application.getApplicationId()),
                ProjectMaterialRequisitionRespVO.class);
        response.setItems(BeanUtils.toBean(
                materialRequisitionService.getMaterialRequisitionItemList(application.getApplicationId()),
                ProjectMaterialRequisitionRespVO.Item.class));
        return materialResponseAssembler.fill(response).getItems();
    }

    @Override
    public void approveTask(Long userId, BpmTaskApproveReqVO reqVO) {
        validateOperatorUserId(userId);
        validateReasonLength(reqVO.getReason());
        Task task = bpmTaskService.validateTask(userId, reqVO.getId());
        validateBusinessSummary(task.getProcessInstanceId());
        bpmTaskService.approveTask(userId, reqVO);
    }

    @Override
    public void rejectTask(Long userId, BpmTaskRejectReqVO reqVO) {
        validateOperatorUserId(userId);
        if (StrUtil.isBlank(reqVO.getReason())) {
            throw exception(PLAN_APPROVAL_REASON_REQUIRED);
        }
        validateReasonLength(reqVO.getReason());
        Task task = bpmTaskService.validateTask(userId, reqVO.getId());
        validateBusinessSummary(task.getProcessInstanceId());
        bpmTaskService.rejectTask(userId, reqVO);
    }

    private void validateReasonLength(String reason) {
        if (reason != null && reason.codePointCount(0, reason.length()) > 500) {
            throw exception(PLAN_APPROVAL_REASON_TOO_LONG);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private List<String> getApplicationTypes(String applicationType) {
        if (StrUtil.isNotBlank(applicationType)) {
            return Collections.singletonList(applicationType);
        }
        List<String> applicationTypes = new ArrayList<>();
        applicationTypes.add(APPLICATION_TYPE_COST_APPLY);
        applicationTypes.add(APPLICATION_TYPE_MATERIAL_REQUISITION);
        applicationTypes.add(APPLICATION_TYPE_PLAN_APPROVAL);
        return applicationTypes;
    }

    private String getProcessKey(String applicationType) {
        if (APPLICATION_TYPE_COST_APPLY.equals(applicationType)) {
            return projectApplicationProcessConfigService.getCostApplyProcessKey();
        }
        if (APPLICATION_TYPE_MATERIAL_REQUISITION.equals(applicationType)) {
            return projectApplicationProcessConfigService.getMaterialRequisitionProcessKey();
        }
        if (APPLICATION_TYPE_PLAN_APPROVAL.equals(applicationType)) {
            return projectApplicationProcessConfigService.getPlanApprovalProcessKey();
        }
        throw exception(APPLICATION_PROCESS_NOT_EXISTS);
    }

    private ProjectApprovalTaskPageReqVO buildBpmPageReqVO(ProjectApprovalTaskPageReqVO source, String processKey) {
        ProjectApprovalTaskPageReqVO target = new ProjectApprovalTaskPageReqVO();
        target.setPageNo(1);
        target.setPageSize(source.getPageNo() * source.getPageSize());
        target.setName(source.getName());
        target.setCategory(source.getCategory());
        target.setStatus(source.getStatus());
        target.setCreateTime(source.getCreateTime());
        target.setProcessDefinitionKey(processKey);
        return target;
    }

    private ProjectApprovalTaskPageReqVO buildBpmDonePageReqVO(ProjectApprovalTaskPageReqVO source,
                                                               String processKey) {
        ProjectApprovalTaskPageReqVO target = buildBpmPageReqVO(source, processKey);
        target.setPageSize(PageParam.PAGE_SIZE_NONE);
        return target;
    }

    private PageResult<ProjectApprovalTaskRespVO> pageResult(List<ProjectApprovalTaskRespVO> list, long total,
                                                            ProjectApprovalTaskPageReqVO pageReqVO) {
        list.sort(Comparator.comparing(ProjectApprovalTaskRespVO::getCreateTime,
                Comparator.nullsLast(Comparator.naturalOrder())).reversed()
                .thenComparing(ProjectApprovalTaskRespVO::getTaskId));
        int fromIndex = Math.min((pageReqVO.getPageNo() - 1) * pageReqVO.getPageSize(), list.size());
        int toIndex = Math.min(fromIndex + pageReqVO.getPageSize(), list.size());
        return new PageResult<>(new ArrayList<>(list.subList(fromIndex, toIndex)), Math.max(total, list.size()));
    }

    private ProjectApprovalTaskRespVO validateBusinessSummary(String processInstanceId) {
        ProjectApprovalTaskRespVO application = buildBusinessSummary(processInstanceId);
        if (application == null) {
            throw exception(APPLICATION_PROCESS_NOT_EXISTS);
        }
        return application;
    }

    private ProjectApprovalTaskRespVO buildBusinessSummary(String processInstanceId) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectByProcessInstanceId(processInstanceId);
        if (costApply != null) {
            return new ProjectApprovalTaskRespVO()
                    .setApplicationType(APPLICATION_TYPE_COST_APPLY)
                    .setApplicationId(costApply.getId())
                    .setRootApplicationId(resolveRootApplicationId(costApply.getRootApplyId(), costApply.getId()))
                    .setParentApplicationId(costApply.getParentApplyId())
                    .setVersionNo(costApply.getVersionNo())
                    .setLatestFlag(costApply.getLatestFlag())
                    .setApplicationNo(costApply.getApplyNo())
                    .setProjectId(costApply.getProjectId())
                    .setApplicantUserId(costApply.getApplicantUserId())
                    .setApplicantDeptId(costApply.getApplicantDeptId())
                    .setApprovalStatus(costApply.getApprovalStatus())
                    .setAiRiskLevel(costApply.getAiRiskLevel())
                    .setAmount(costApply.getAmount())
                    .setProcessInstanceId(costApply.getProcessInstanceId());
        }
        ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionMapper.selectByProcessInstanceId(processInstanceId);
        if (requisition != null) {
            return new ProjectApprovalTaskRespVO()
                    .setApplicationType(APPLICATION_TYPE_MATERIAL_REQUISITION)
                    .setApplicationId(requisition.getId())
                    .setRootApplicationId(resolveRootApplicationId(requisition.getRootApplyId(), requisition.getId()))
                    .setParentApplicationId(requisition.getParentApplyId())
                    .setVersionNo(requisition.getVersionNo())
                    .setLatestFlag(requisition.getLatestFlag())
                    .setApplicationNo(requisition.getRequisitionNo())
                    .setProjectId(requisition.getProjectId())
                    .setApplicantUserId(requisition.getApplicantUserId())
                    .setApplicantDeptId(requisition.getApplicantDeptId())
                    .setApprovalStatus(requisition.getApprovalStatus())
                    .setAiRiskLevel(requisition.getAiRiskLevel())
                    .setProcessInstanceId(requisition.getProcessInstanceId());
        }
        ProjectPlanApprovalDO planApproval = projectPlanApprovalMapper.selectByProcessInstanceId(processInstanceId);
        if (planApproval != null) {
            return new ProjectApprovalTaskRespVO()
                    .setApplicationType(APPLICATION_TYPE_PLAN_APPROVAL)
                    .setApplicationId(planApproval.getId())
                    .setApplicationNo(planApproval.getPlanNo())
                    .setAmount(planApproval.getAmount())
                    .setProjectId(planApproval.getProjectId())
                    .setApplicantUserId(planApproval.getApplicantUserId())
                    .setApplicantDeptId(planApproval.getApplicantDeptId())
                    .setApprovalStatus(planApproval.getStatus())
                    .setProcessInstanceId(planApproval.getProcessInstanceId());
        }
        return null;
    }

    private List<ProjectApprovalApplicationVersionRespVO> buildVersionChain(
            ProjectApprovalTaskRespVO application) {
        if (APPLICATION_TYPE_COST_APPLY.equals(application.getApplicationType())) {
            return buildCostApplyVersionChain(resolveRootApplicationId(application.getRootApplicationId(),
                    application.getApplicationId()));
        }
        if (APPLICATION_TYPE_MATERIAL_REQUISITION.equals(application.getApplicationType())) {
            return buildMaterialRequisitionVersionChain(resolveRootApplicationId(application.getRootApplicationId(),
                    application.getApplicationId()));
        }
        return Collections.emptyList();
    }

    private ProjectAiResultRespVO buildAiResult(ProjectApprovalTaskRespVO application) {
        if (APPLICATION_TYPE_COST_APPLY.equals(application.getApplicationType())) {
            return getLatestAiResult(ProjectBizTypeConstants.COST_APPLY, application.getApplicationId());
        }
        if (APPLICATION_TYPE_MATERIAL_REQUISITION.equals(application.getApplicationType())) {
            return getLatestAiResult(ProjectBizTypeConstants.MATERIAL_REQUISITION, application.getApplicationId());
        }
        return null;
    }

    private ProjectAiResultRespVO getLatestAiResult(String bizType, Long bizId) {
        List<ProjectAiAnalysisResultDO> results = projectAiAnalysisResultMapper.selectListByBiz(bizType, bizId);
        if (CollUtil.isEmpty(results)) {
            return null;
        }
        return BeanUtils.toBean(results.get(0), ProjectAiResultRespVO.class);
    }

    private List<ProjectApprovalApplicationVersionRespVO> buildCostApplyVersionChain(Long rootApplyId) {
        List<ProjectCostApplyDO> versionList = projectCostApplyMapper.selectVersionChain(rootApplyId);
        if (CollUtil.isEmpty(versionList)) {
            return Collections.emptyList();
        }
        List<ProjectApprovalApplicationVersionRespVO> result = new ArrayList<>(versionList.size());
        for (ProjectCostApplyDO costApply : versionList) {
            result.add(new ProjectApprovalApplicationVersionRespVO()
                    .setApplicationType(APPLICATION_TYPE_COST_APPLY)
                    .setApplicationId(costApply.getId())
                    .setRootApplicationId(resolveRootApplicationId(costApply.getRootApplyId(), costApply.getId()))
                    .setParentApplicationId(costApply.getParentApplyId())
                    .setVersionNo(costApply.getVersionNo())
                    .setLatestFlag(costApply.getLatestFlag())
                    .setApplicationNo(costApply.getApplyNo())
                    .setProjectId(costApply.getProjectId())
                    .setApprovalStatus(costApply.getApprovalStatus())
                    .setProcessInstanceId(costApply.getProcessInstanceId())
                    .setAmount(costApply.getAmount()));
        }
        return result;
    }

    private List<ProjectApprovalApplicationVersionRespVO> buildMaterialRequisitionVersionChain(Long rootApplyId) {
        List<ProjectMaterialRequisitionDO> versionList =
                projectMaterialRequisitionMapper.selectVersionChain(rootApplyId);
        if (CollUtil.isEmpty(versionList)) {
            return Collections.emptyList();
        }
        List<ProjectApprovalApplicationVersionRespVO> result = new ArrayList<>(versionList.size());
        for (ProjectMaterialRequisitionDO requisition : versionList) {
            result.add(new ProjectApprovalApplicationVersionRespVO()
                    .setApplicationType(APPLICATION_TYPE_MATERIAL_REQUISITION)
                    .setApplicationId(requisition.getId())
                    .setRootApplicationId(resolveRootApplicationId(requisition.getRootApplyId(), requisition.getId()))
                    .setParentApplicationId(requisition.getParentApplyId())
                    .setVersionNo(requisition.getVersionNo())
                    .setLatestFlag(requisition.getLatestFlag())
                    .setApplicationNo(requisition.getRequisitionNo())
                    .setProjectId(requisition.getProjectId())
                    .setApprovalStatus(requisition.getApprovalStatus())
                    .setProcessInstanceId(requisition.getProcessInstanceId()));
        }
        return result;
    }

    private Long resolveRootApplicationId(Long rootApplicationId, Long applicationId) {
        return rootApplicationId != null ? rootApplicationId : applicationId;
    }

    private void fillTodoTask(ProjectApprovalTaskRespVO taskRespVO, Task task) {
        taskRespVO.setTaskId(task.getId())
                .setTaskName(task.getName())
                .setProcessInstanceId(task.getProcessInstanceId())
                .setTaskDefinitionKey(task.getTaskDefinitionKey())
                .setStatus(BpmTaskStatusEnum.RUNNING.getStatus())
                .setCreateTime(DateUtils.of(task.getCreateTime()));
    }

    private void fillDoneTask(ProjectApprovalTaskRespVO taskRespVO, HistoricTaskInstance task) {
        taskRespVO.setTaskId(task.getId())
                .setTaskName(task.getName())
                .setProcessInstanceId(task.getProcessInstanceId())
                .setTaskDefinitionKey(task.getTaskDefinitionKey())
                .setStatus(FlowableUtils.getTaskStatus(task))
                .setReason(FlowableUtils.getTaskReason(task))
                .setCreateTime(DateUtils.of(task.getCreateTime()))
                .setEndTime(DateUtils.of(task.getEndTime()))
                .setDurationInMillis(task.getDurationInMillis());
    }

    private List<BpmTaskRespVO> buildHistoryTasks(String processInstanceId) {
        List<HistoricTaskInstance> taskList = bpmTaskService.getTaskListByProcessInstanceId(processInstanceId, true);
        if (CollUtil.isEmpty(taskList)) {
            return Collections.emptyList();
        }
        List<BpmTaskRespVO> historyTasks = new ArrayList<>(taskList.size());
        for (HistoricTaskInstance task : taskList) {
            BpmTaskRespVO taskRespVO = new BpmTaskRespVO();
            taskRespVO.setId(task.getId());
            taskRespVO.setName(task.getName());
            taskRespVO.setProcessInstanceId(task.getProcessInstanceId());
            taskRespVO.setTaskDefinitionKey(task.getTaskDefinitionKey());
            taskRespVO.setStatus(FlowableUtils.getTaskStatus(task));
            taskRespVO.setReason(FlowableUtils.getTaskReason(task));
            taskRespVO.setCreateTime(DateUtils.of(task.getCreateTime()));
            taskRespVO.setEndTime(DateUtils.of(task.getEndTime()));
            taskRespVO.setDurationInMillis(task.getDurationInMillis());
            historyTasks.add(taskRespVO);
        }
        return historyTasks;
    }

}
