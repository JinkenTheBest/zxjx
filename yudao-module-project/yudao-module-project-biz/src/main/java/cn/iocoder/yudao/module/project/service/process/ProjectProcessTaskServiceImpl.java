package cn.iocoder.yudao.module.project.service.process;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchRecordReqDTO;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collections;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_TYPE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_ALREADY_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_OPERATOR_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_PROGRESS_INCOMPLETE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_TOPOLOGY_FROZEN;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;

@Service
@Slf4j
@Validated
public class ProjectProcessTaskServiceImpl implements ProjectProcessTaskService {

    @Resource
    private cn.iocoder.yudao.module.project.service.labor.ProjectProcessLaborService processLaborService;

    // 工费影响同月全部项目，必须先锁月份及完整项目并集；财务规则仍由月费领域负责。
    @Resource private ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Resource private ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;

    private static final int PROGRESS_SCALE = 4;
    private static final int OPERATION_TEXT_MAX_LENGTH = 500;
    private static final BigDecimal FINISHED_PROGRESS = new BigDecimal("100.0000");
    private static final String OBJECT_CODE = "project_process_task";

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Resource
    private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Resource
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Resource
    private ProjectDispatchHistoryService projectDispatchHistoryService;
    @Resource
    private ProjectLifecycleService projectLifecycleService;
    @Resource
    private ProjectProcessHandoverService projectProcessHandoverService;
    @Resource
    private ProjectProcessProgressService projectProcessProgressService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectTemplateDispatchService projectTemplateDispatchService;
    @Resource
    private ProjectAcceptanceApplicationService projectAcceptanceApplicationService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void generateFromTemplate(Long projectId, Long templateId, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectBaseDO project = validateProjectExistsForUpdate(projectId);
        validateProcessProject(project);
        projectTechnicalPrepareService.validateProjectTechnicalConfirmed(projectId);
        validateTemplateExists(templateId);
        List<ProjectProcessTaskDO> existingTasks = projectProcessTaskMapper.selectListByProjectIdForProgress(projectId);
        if (existingTasks.stream()
                .anyMatch(task -> !isStatus(task, ProjectProcessStatusEnum.PENDING))) {
            throw exception(PROCESS_TASK_TOPOLOGY_FROZEN);
        }
        if (existingTasks.stream().anyMatch(task -> ObjectUtil.equal(task.getTemplateId(), templateId))) {
            throw exception(PROCESS_TASK_ALREADY_EXISTS);
        }
        List<ProjectProcessTemplateItemDO> templateItems =
                projectProcessTemplateItemMapper.selectListByTemplateId(templateId);
        if (CollUtil.isEmpty(templateItems)) {
            throw exception(PROCESS_TEMPLATE_ITEM_EMPTY);
        }
        ProjectProcessPlanPolicy.validateGeneration(project, templateItems);
        List<ProjectProcessTaskDO> generatedTasks = templateItems.stream()
                .map(item -> buildTask(projectId, templateId, item))
                .collect(Collectors.toList());
        projectProcessTaskMapper.insertBatch(generatedTasks);
        for (ProjectProcessTaskDO task : generatedTasks) {
            projectTemplateDispatchService.synchronize(project, task, operatorUserId, false);
        }
        projectProcessProgressService.recalculateProjectProgress(projectId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void assignProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason) {
        assignProcessTask(id, ownerDeptId, ownerUserId, operatorUserId, reason, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void assignProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            BigDecimal additionalLaborAmount, LocalDate feeDate, String requestId) {
        assignProcessTask(id, ownerDeptId, ownerUserId, operatorUserId, reason, additionalLaborAmount, null, feeDate, requestId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void assignProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            BigDecimal additionalLaborAmount, BigDecimal taxRate, LocalDate feeDate, String requestId) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeOptionalOperationText(reason);
        LocalDate operationDate = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        ProjectProcessTaskDO taskSnapshot = validateProcessTaskExists(id);
        ProjectMonthlyExpenseLockService.LockedScope monthlyScope = null;
        if (additionalLaborAmount != null) {
            ProjectBaseDO authorizedProject = projectBaseMapper.selectById(taskSnapshot.getProjectId());
            if (authorizedProject == null) throw exception(PROJECT_NOT_EXISTS);
            validateProcessProject(authorizedProject);
            monthlyScope = monthlyExpenseLockService.lockForMonths(Collections.singleton(YearMonth.from(operationDate)),
                    Collections.singleton(taskSnapshot.getProjectId()));
        }
        ProjectBaseDO project = validateProjectExistsForUpdate(taskSnapshot.getProjectId());
        validateProcessProject(project);
        ProjectProcessTaskDO task = validateProcessTaskExistsForUpdate(id);
        validateTaskSnapshotUnchanged(taskSnapshot, task);
        if (processLaborService.isRetry(task, ownerDeptId, ownerUserId, operatorUserId, "assign",
                normalizedReason, additionalLaborAmount, taxRate, feeDate, requestId, operationDate)) return;
        validateTaskDispatchable(task);
        validateNoPendingRelatedReview(id);
        boolean sameOwner = ObjectUtil.equal(task.getOwnerDeptId(), ownerDeptId)
                && ObjectUtil.equal(task.getOwnerUserId(), ownerUserId);
        // 已有对应的有效派工记录才属于重复派工；历史模板任务可能尚未留存记录。
        boolean hasCurrentOwner = (task.getOwnerDeptId() != null || task.getOwnerUserId() != null)
                && projectDispatchHistoryService.hasEffectiveDispatchHistory(
                        id, task.getOwnerDeptId(), task.getOwnerUserId());
        if (sameOwner && hasCurrentOwner && additionalLaborAmount == null) {
            processLaborService.preserveInitial(task);
            return;
        }
        projectTechnicalPrepareService.validateProjectTechnicalConfirmed(task.getProjectId());
        processLaborService.preserveInitial(task);
        if (!sameOwner) {
            validateTaskUpdated("assign process task", projectProcessTaskMapper.updateById(
                    ProjectProcessTaskDO.builder()
                            .id(id)
                            .ownerDeptId(ownerDeptId)
                            .ownerUserId(ownerUserId)
                            .build()));
        }
        Long dispatchHistoryId = projectDispatchHistoryService.recordDispatch(ProjectDispatchRecordReqDTO.builder()
                .projectId(task.getProjectId())
                .processTaskId(id)
                .actionType(resolveDispatchAction(hasCurrentOwner))
                .fromOwnerDeptId(hasCurrentOwner ? task.getOwnerDeptId() : null)
                .fromOwnerUserId(hasCurrentOwner ? task.getOwnerUserId() : null)
                .toOwnerDeptId(ownerDeptId)
                .toOwnerUserId(ownerUserId)
                .transferProgress(task.getProgressPercent())
                .operatorUserId(operatorUserId)
                .reason(normalizedReason)
                .beforeSnapshot(taskSnapshot(task))
                .afterSnapshot(taskSnapshot(task, task.getStatus(), ownerDeptId, ownerUserId,
                        task.getProgressPercent(), task.getStartTime(), task.getFinishTime(), task.getRemark()))
                .build());
        advanceDispatchStatus(project, operatorUserId, normalizedReason);
        ProjectProcessLaborDO labor = processLaborService.recordAdditional(task, ownerDeptId, ownerUserId, operatorUserId,
                "assign", normalizedReason, additionalLaborAmount, taxRate, feeDate, requestId, dispatchHistoryId, operationDate);
        // 首次有效分派时固定原始工费归属；已存在事实不会改写。
        ProjectProcessTaskDO initialOwner = ProjectProcessTaskDO.builder().id(task.getId()).projectId(task.getProjectId())
                .initialLaborAmount(task.getInitialLaborAmount()).taxRate(task.getTaxRate())
                .netInitialLaborAmount(task.getNetInitialLaborAmount())
                .ownerDeptId(ownerDeptId).ownerUserId(ownerUserId).build();
        processLaborService.preserveInitial(initialOwner);
        createTaskOperationLog(task, hasCurrentOwner ? "process_task_reassign" : "process_task_assign",
                hasCurrentOwner ? "工序改派" : "工序派工", operatorUserId, normalizedReason, null,
                taskSnapshot(task), withAdditionalLabor(taskSnapshotWithDispatchHistory(dispatchHistoryId, task,
                        task.getStatus(), ownerDeptId, ownerUserId, task.getProgressPercent(), task.getStartTime(),
                        task.getFinishTime(), task.getRemark()), labor));
        if (additionalLaborAmount != null && task.getStartTime() != null) {
            monthlyExpenseAllocationService.recalculateMonths(monthlyScope, operatorUserId, null, "工序派工追加工费");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void supplementProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason) {
        supplementProcessTask(id, ownerDeptId, ownerUserId, operatorUserId, reason, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void supplementProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            BigDecimal additionalLaborAmount, LocalDate feeDate, String requestId) {
        supplementProcessTask(id, ownerDeptId, ownerUserId, operatorUserId, reason, additionalLaborAmount, null, feeDate, requestId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void supplementProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            BigDecimal additionalLaborAmount, BigDecimal taxRate, LocalDate feeDate, String requestId) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeOptionalOperationText(reason);
        LocalDate operationDate = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        ProjectProcessTaskDO taskSnapshot = validateProcessTaskExists(id);
        ProjectMonthlyExpenseLockService.LockedScope monthlyScope = null;
        if (additionalLaborAmount != null) {
            ProjectBaseDO authorizedProject = projectBaseMapper.selectById(taskSnapshot.getProjectId());
            if (authorizedProject == null) throw exception(PROJECT_NOT_EXISTS);
            validateProcessProject(authorizedProject);
            monthlyScope = monthlyExpenseLockService.lockForMonths(Collections.singleton(YearMonth.from(operationDate)),
                    Collections.singleton(taskSnapshot.getProjectId()));
        }
        validateProcessProject(validateProjectExistsForUpdate(taskSnapshot.getProjectId()));
        ProjectProcessTaskDO task = validateProcessTaskExistsForUpdate(id);
        validateTaskSnapshotUnchanged(taskSnapshot, task);
        if (processLaborService.isRetry(task, ownerDeptId, ownerUserId, operatorUserId, "supplement",
                normalizedReason, additionalLaborAmount, taxRate, feeDate, requestId, operationDate)) return;
        validateTaskDispatchable(task);
        validateNoPendingRelatedReview(id);
        projectTechnicalPrepareService.validateProjectTechnicalConfirmed(task.getProjectId());
        processLaborService.preserveInitial(task);
        Long dispatchHistoryId = projectDispatchHistoryService.recordDispatch(ProjectDispatchRecordReqDTO.builder()
                .projectId(task.getProjectId())
                .processTaskId(id)
                .actionType(ProjectDispatchActionEnum.SUPPLEMENT.getAction())
                .fromOwnerDeptId(task.getOwnerDeptId())
                .fromOwnerUserId(task.getOwnerUserId())
                .toOwnerDeptId(ownerDeptId)
                .toOwnerUserId(ownerUserId)
                .transferProgress(task.getProgressPercent())
                .operatorUserId(operatorUserId)
                .reason(normalizedReason)
                .beforeSnapshot(taskSnapshot(task))
                .afterSnapshot(historySupplementSnapshot(task, ownerDeptId, ownerUserId))
                .build());
        ProjectProcessLaborDO labor = processLaborService.recordAdditional(task, ownerDeptId, ownerUserId, operatorUserId,
                "supplement", normalizedReason, additionalLaborAmount, taxRate, feeDate, requestId, dispatchHistoryId, operationDate);
        createTaskOperationLog(task, "process_task_supplement", "工序补派", operatorUserId, normalizedReason, null,
                taskSnapshot(task), withAdditionalLabor(supplementSnapshot(dispatchHistoryId, ownerDeptId, ownerUserId), labor));
        if (additionalLaborAmount != null && task.getStartTime() != null) {
            monthlyExpenseAllocationService.recalculateMonths(monthlyScope, operatorUserId, null, "工序增派追加工费");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawProcessTask(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredOperationText(reason);
        ProjectProcessTaskDO taskSnapshot = validateProcessTaskExists(id);
        validateProcessProject(validateProjectExistsForUpdate(taskSnapshot.getProjectId()));
        ProjectProcessTaskDO task = validateProcessTaskExistsForUpdate(id);
        validateTaskSnapshotUnchanged(taskSnapshot, task);
        if (!isStatus(task, ProjectProcessStatusEnum.PENDING)
                || (task.getOwnerDeptId() == null && task.getOwnerUserId() == null)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
        validateNoPendingRelatedReview(id);
        processLaborService.preserveInitial(task);
        validateTaskUpdated("withdraw process task", projectProcessTaskMapper.update(null,
                new UpdateWrapper<ProjectProcessTaskDO>()
                .eq("id", id)
                .set("owner_dept_id", null)
                .set("owner_user_id", null)));
        Long dispatchHistoryId = projectDispatchHistoryService.recordDispatch(ProjectDispatchRecordReqDTO.builder()
                .projectId(task.getProjectId())
                .processTaskId(id)
                .actionType(ProjectDispatchActionEnum.WITHDRAW.getAction())
                .fromOwnerDeptId(task.getOwnerDeptId())
                .fromOwnerUserId(task.getOwnerUserId())
                .transferProgress(task.getProgressPercent())
                .operatorUserId(operatorUserId)
                .reason(normalizedReason)
                .beforeSnapshot(taskSnapshot(task))
                .afterSnapshot(taskSnapshot(task, task.getStatus(), null, null, task.getProgressPercent(),
                        task.getStartTime(), task.getFinishTime(), task.getRemark()))
                .build());
        createTaskOperationLog(task, "process_task_withdraw", "撤回工序派工", operatorUserId, normalizedReason, null,
                taskSnapshot(task), taskSnapshotWithDispatchHistory(dispatchHistoryId, task, task.getStatus(),
                        null, null, task.getProgressPercent(), task.getStartTime(), task.getFinishTime(),
                        task.getRemark()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void startProcessTask(Long id, Long operatorUserId) {
        try {
            doStartProcessTask(id, operatorUserId);
        } catch (ServiceException failure) {
            log.warn("工序开始失败：{}，工序编号={}", failure.getMessage(), id);
            throw failure;
        } catch (RuntimeException failure) {
            log.error("工序开始失败：工序、费用、项目或操作记录保存异常，工序编号={}", id, failure);
            throw invalidParamException("工序开始失败：数据处理未完成，请稍后重试");
        }
    }

    private void doStartProcessTask(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        LocalDateTime operationTime = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        ProjectProcessTaskDO taskSnapshot = validateProcessTaskExists(id);
        // 开始权限来自任务负责人，不能改成项目负责人范围；锁后仍复核当前负责人。
        validateTaskOwner(taskSnapshot, operatorUserId);
        ProjectMonthlyExpenseLockService.LockedScope monthlyScope = null;
        if (taskSnapshot.getStartTime() == null) {
            monthlyScope = monthlyExpenseLockService.lockForMonths(Collections.singleton(YearMonth.from(operationTime)),
                    Collections.singleton(taskSnapshot.getProjectId()));
        }
        ProjectBaseDO project = validateProjectExistsForProcessFlowUpdate(taskSnapshot.getProjectId());
        ProjectProcessTaskDO previousTask;
        try {
            previousTask = projectProcessTaskMapper.selectPreviousTask(taskSnapshot);
        } catch (PessimisticLockingFailureException ex) {
            throw exception(PROCESS_HANDOVER_STATUS_INVALID);
        }
        ProjectProcessTaskDO task = validateProcessTaskExistsForUpdate(id);
        validateTaskSnapshotUnchanged(taskSnapshot, task);
        validateTaskStartable(task, operatorUserId);
        if (taskSnapshot.getStartTime() != null && task.getStartTime() == null) {
            throw invalidParamException("工序开始失败：实际开始日期已变化，请重新提交");
        }
        if (previousTask != null) {
            projectProcessHandoverService.validatePreviousTaskApproved(previousTask.getId(), id);
        }
        projectTechnicalPrepareService.validateProjectTechnicalConfirmed(task.getProjectId());
        // 兼容旧版本已生成且带负责人的模板工序，不要求再次手工派工。
        projectTemplateDispatchService.synchronize(project, task, operatorUserId, true);
        validateProjectStartable(project);
        LocalDateTime startTime = task.getStartTime() == null ? operationTime : task.getStartTime();
        validateTaskUpdated("start process task", projectProcessTaskMapper.updateById(ProjectProcessTaskDO.builder()
                .id(id)
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .startTime(startTime)
                .build()));
        // 暂停恢复保留实际开始时间，不补记历史工费。
        if (task.getStartTime() == null) {
            processLaborService.postAtStart(task, startTime);
        }
        if (isProjectStatus(project, ProjectMainStatusEnum.DISPATCHED)) {
            projectLifecycleService.transitionForProcessFlow(ProjectLifecycleTransitionReqDTO.builder()
                    .projectId(project.getId())
                    .targetStatus(ProjectMainStatusEnum.PRODUCING.getStatus())
                    .actionType("start_production")
                    .actionName("开始生产")
                    .operatorUserId(operatorUserId)
                    .build());
        }
        createTaskOperationLog(task, "process_task_start", "开始工序", operatorUserId, null, null,
                taskSnapshot(task), taskSnapshot(task, ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        task.getOwnerDeptId(), task.getOwnerUserId(), task.getProgressPercent(), startTime,
                        task.getFinishTime(), task.getRemark()));
        if (task.getStartTime() == null) {
            monthlyExpenseAllocationService.recalculateMonths(monthlyScope, operatorUserId, null, "工序首次开始工费入账");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void pauseProcessTask(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectProcessTaskDO taskSnapshot = validateProcessTaskExists(id);
        ProjectBaseDO project = validateProjectExistsForProcessFlowUpdate(taskSnapshot.getProjectId());
        validateProjectProducing(project);
        ProjectProcessTaskDO task = validateProcessTaskExistsForUpdate(id);
        validateTaskSnapshotUnchanged(taskSnapshot, task);
        validateTaskOwner(task, operatorUserId);
        if (!isStatus(task, ProjectProcessStatusEnum.IN_PROGRESS)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
        validateTaskUpdated("pause process task", projectProcessTaskMapper.updateById(ProjectProcessTaskDO.builder()
                .id(id)
                .status(ProjectProcessStatusEnum.PAUSED.getStatus())
                .build()));
        createTaskOperationLog(task, "process_task_pause", "暂停工序", operatorUserId, null, null,
                taskSnapshot(task), taskSnapshot(task, ProjectProcessStatusEnum.PAUSED.getStatus(),
                        task.getOwnerDeptId(), task.getOwnerUserId(), task.getProgressPercent(), task.getStartTime(),
                        task.getFinishTime(), task.getRemark()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishProcessTask(Long id, Long operatorUserId, List<String> attachmentUrls, String remark) {
        try {
            doFinishProcessTask(id, operatorUserId, attachmentUrls, remark);
        } catch (ServiceException failure) {
            log.warn("工序完成失败：{}，工序编号={}", failure.getMessage(), id);
            throw failure;
        } catch (RuntimeException failure) {
            log.error("工序完成失败：工序、项目、初验或操作记录保存异常，工序编号={}", id, failure);
            throw invalidParamException("工序完成失败：数据处理未完成，请稍后重试");
        }
    }

    private void doFinishProcessTask(Long id, Long operatorUserId, List<String> attachmentUrls, String remark) {
        validateOperatorUserId(operatorUserId);
        String normalizedRemark = normalizeOptionalOperationText(remark);
        ProjectProcessTaskDO taskSnapshot = validateProcessTaskExists(id);
        ProjectBaseDO project = validateProjectExistsForProcessFlowUpdate(taskSnapshot.getProjectId());
        ProjectProcessTaskDO task = validateProcessTaskExistsForUpdate(id);
        validateTaskSnapshotUnchanged(taskSnapshot, task);
        validateTaskOwner(task, operatorUserId);
        if (isStatus(task, ProjectProcessStatusEnum.FINISHED)
                && projectProcessTaskMapper.selectNextTask(task) == null) {
            if (CollUtil.isNotEmpty(attachmentUrls)) {
                throw exception(PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED);
            }
            projectAcceptanceApplicationService.findProcessingInitial(operatorUserId, id);
            return;
        }
        validateProjectProducing(project);
        if (!isStatus(task, ProjectProcessStatusEnum.IN_PROGRESS)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
        if (task.getProgressPercent() == null || task.getProgressPercent().compareTo(FINISHED_PROGRESS) < 0) {
            throw exception(PROCESS_TASK_PROGRESS_INCOMPLETE);
        }
        if (projectProcessTaskMapper.selectNextTask(task) != null) {
            projectProcessHandoverService.submit(id, operatorUserId, attachmentUrls, normalizedRemark);
            createTaskOperationLog(task, "process_task_finish", "完成工序", operatorUserId, null, normalizedRemark,
                    taskSnapshot(task), taskSnapshot(task, ProjectProcessStatusEnum.PENDING_REVIEW.getStatus(),
                            task.getOwnerDeptId(), task.getOwnerUserId(), task.getProgressPercent(),
                            task.getStartTime(), task.getFinishTime(), task.getRemark()));
            return;
        }
        if (CollUtil.isNotEmpty(attachmentUrls)) {
            throw exception(PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED);
        }
        LocalDateTime finishTime = LocalDateTime.now();
        validateTaskUpdated("finish process task", projectProcessTaskMapper.updateById(ProjectProcessTaskDO.builder()
                .id(id)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .progressPercent(FINISHED_PROGRESS)
                .finishTime(finishTime)
                .remark(normalizedRemark)
                .build()));
        projectProcessProgressService.recalculateProjectProgress(task.getProjectId());
        advanceFinalTaskToPendingAcceptance(project, operatorUserId, normalizedRemark);
        projectAcceptanceApplicationService.createProcessingInitial(operatorUserId, id);
        createTaskOperationLog(task, "process_task_finish", "完成工序", operatorUserId, null, normalizedRemark,
                taskSnapshot(task), taskSnapshot(task, ProjectProcessStatusEnum.FINISHED.getStatus(),
                        task.getOwnerDeptId(), task.getOwnerUserId(), FINISHED_PROGRESS, task.getStartTime(),
                        finishTime, normalizedRemark));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateProjectProgress(Long projectId) {
        projectProcessProgressService.recalculateProjectProgress(projectId);
    }

    @Override
    public PageResult<ProjectProcessTaskDO> getProcessTaskPage(ProjectProcessTaskPageReqVO pageReqVO) {
        return projectProcessTaskMapper.selectPage(pageReqVO);
    }

    @Override
    public ProjectProcessTaskDO getProcessTask(Long id) {
        return validateProcessTaskExists(id);
    }

    @Override
    public PageResult<ProjectProcessTaskDO> getMyProcessTaskPage(Long ownerUserId, ProjectProcessTaskPageReqVO pageReqVO) {
        return projectProcessTaskMapper.selectMyPage(ownerUserId, pageReqVO);
    }

    @Override
    public ProjectProcessTaskDO getMyProcessTask(Long ownerUserId, Long id) {
        ProjectProcessTaskDO task = projectProcessTaskMapper.selectByIdAndOwnerUserId(id, ownerUserId);
        if (task == null) {
            throw exception(PROCESS_TASK_NOT_EXISTS);
        }
        return task;
    }

    private void validateProcessProject(ProjectBaseDO project) {
        if (ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())) {
            log.warn("加工工序操作失败：维修项目不允许生成或派发加工工序，项目编号={}", project.getId());
            throw exception0(
                    PROJECT_TYPE_INVALID.getCode(),
                    "加工工序操作失败：维修项目不允许生成或派发加工工序");
        }
    }

    private ProjectBaseDO validateProjectExistsForUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private ProjectBaseDO validateProjectExistsForProcessFlowUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForProcessFlowForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void validateProjectStartable(ProjectBaseDO project) {
        if (!StrUtil.equalsAny(project.getStatus(), ProjectMainStatusEnum.DISPATCHED.getStatus(),
                ProjectMainStatusEnum.PRODUCING.getStatus())) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private void validateProjectProducing(ProjectBaseDO project) {
        if (!ObjectUtil.equal(project.getStatus(), ProjectMainStatusEnum.PRODUCING.getStatus())) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private void validateTaskSnapshotUnchanged(ProjectProcessTaskDO taskSnapshot, ProjectProcessTaskDO task) {
        if (ObjectUtil.notEqual(taskSnapshot.getProjectId(), task.getProjectId())
                || ObjectUtil.notEqual(taskSnapshot.getSortNo(), task.getSortNo())) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
    }

    private ProjectProcessTemplateDO validateTemplateExists(Long templateId) {
        ProjectProcessTemplateDO template = projectProcessTemplateMapper.selectByIdForUpdate(templateId);
        if (template == null) {
            throw exception(PROCESS_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    private ProjectProcessTaskDO validateProcessTaskExists(Long id) {
        ProjectProcessTaskDO task = projectProcessTaskMapper.selectById(id);
        if (task == null) {
            throw exception(PROCESS_TASK_NOT_EXISTS);
        }
        return task;
    }

    private ProjectProcessTaskDO validateProcessTaskExistsForUpdate(Long id) {
        ProjectProcessTaskDO task = projectProcessTaskMapper.selectByIdForUpdate(id);
        if (task == null) {
            throw exception(PROCESS_TASK_NOT_EXISTS);
        }
        return task;
    }

    private void validateNoPendingRelatedReview(Long taskId) {
        if (projectProcessHandoverReviewMapper.selectPendingByRelatedTaskId(taskId) != null) {
            throw exception(PROCESS_HANDOVER_STATUS_INVALID);
        }
    }

    private void validateTaskOwner(ProjectProcessTaskDO task, Long operatorUserId) {
        if (ObjectUtil.notEqual(task.getOwnerUserId(), operatorUserId)) {
            throw exception(PROCESS_TASK_OPERATOR_UNAUTHORIZED);
        }
    }

    private void validateTaskStartable(ProjectProcessTaskDO task, Long operatorUserId) {
        validateTaskOwner(task, operatorUserId);
        if (!isStatus(task, ProjectProcessStatusEnum.PENDING)
                && !isStatus(task, ProjectProcessStatusEnum.PAUSED)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
    }

    private void validateTaskDispatchable(ProjectProcessTaskDO task) {
        if (!isStatus(task, ProjectProcessStatusEnum.PENDING)
                && !isStatus(task, ProjectProcessStatusEnum.IN_PROGRESS)
                && !isStatus(task, ProjectProcessStatusEnum.PAUSED)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
    }

    private void validateTaskUpdated(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=1");
        }
    }

    private ProjectProcessTaskDO buildTask(Long projectId, Long templateId, ProjectProcessTemplateItemDO item) {
        return ProjectProcessTaskDO.builder()
                .projectId(projectId)
                .templateId(templateId)
                .templateItemId(item.getId())
                .processCode(item.getProcessCode())
                .processName(item.getProcessName())
                .sortNo(item.getSortNo())
                .weightPercent(defaultDecimal(item.getWeightPercent()))
                .initialLaborAmount(item.getInitialLaborAmount())
                .taxRate(item.getTaxRate())
                .netInitialLaborAmount(item.getNetInitialLaborAmount())
                .targetQty(item.getTargetQty())
                .planStartDate(item.getPlanStartDate())
                .planFinishDate(item.getPlanFinishDate())
                .ownerDeptId(item.getDefaultOwnerDeptId())
                .ownerUserId(item.getDefaultOwnerUserId())
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(BigDecimal.ZERO.setScale(PROGRESS_SCALE))
                .remark(item.getRemark())
                .build();
    }

    private boolean isStatus(ProjectProcessTaskDO task, ProjectProcessStatusEnum status) {
        return ObjectUtil.equal(status.getStatus(), task.getStatus());
    }

    private String resolveDispatchAction(boolean hasCurrentOwner) {
        return hasCurrentOwner
                ? ProjectDispatchActionEnum.REASSIGN.getAction()
                : ProjectDispatchActionEnum.DISPATCH.getAction();
    }

    private void advanceDispatchStatus(ProjectBaseDO project, Long operatorUserId, String reason) {
        if (isProjectStatus(project, ProjectMainStatusEnum.TECHNICAL_CONFIRMED)) {
            projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                    .projectId(project.getId())
                    .targetStatus(ProjectMainStatusEnum.PENDING_DISPATCH.getStatus())
                    .actionType("pending_dispatch")
                    .actionName("待分派")
                    .operatorUserId(operatorUserId)
                    .reason(reason)
                    .build());
            projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                    .projectId(project.getId())
                    .targetStatus(ProjectMainStatusEnum.DISPATCHED.getStatus())
                    .actionType("dispatch")
                    .actionName("派工")
                    .operatorUserId(operatorUserId)
                    .reason(reason)
                    .build());
            return;
        }
        if (isProjectStatus(project, ProjectMainStatusEnum.PENDING_DISPATCH)) {
            projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                    .projectId(project.getId())
                    .targetStatus(ProjectMainStatusEnum.DISPATCHED.getStatus())
                    .actionType("dispatch")
                    .actionName("派工")
                    .operatorUserId(operatorUserId)
                    .reason(reason)
                    .build());
        }
    }

    private boolean isProjectStatus(ProjectBaseDO project, ProjectMainStatusEnum status) {
        return ObjectUtil.equal(status.getStatus(), project.getStatus());
    }

    private void advanceFinalTaskToPendingAcceptance(ProjectBaseDO project, Long operatorUserId, String remark) {
        if (isProjectStatus(project, ProjectMainStatusEnum.PRODUCING)) {
            projectLifecycleService.transitionForProcessFlow(ProjectLifecycleTransitionReqDTO.builder()
                    .projectId(project.getId())
                    .targetStatus(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                    .actionType("production_finished")
                    .actionName("生产完工")
                    .operatorUserId(operatorUserId)
                    .reason(remark)
                    .build());
        }
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String normalizeOptionalOperationText(String value) {
        if (value == null) {
            return null;
        }
        String normalizedValue = value.trim();
        if (exceedsOperationTextMaxLength(normalizedValue)) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        return normalizedValue;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw exception(PROCESS_TASK_OPERATOR_UNAUTHORIZED);
        }
    }

    private String normalizeRequiredOperationText(String value) {
        if (StrUtil.isBlank(value)) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        return normalizeOptionalOperationText(value);
    }

    private boolean exceedsOperationTextMaxLength(String value) {
        return value.codePointCount(0, value.length()) > OPERATION_TEXT_MAX_LENGTH;
    }

    private void createTaskOperationLog(ProjectProcessTaskDO task, String actionType, String actionName,
            Long operatorUserId, String reason, String remark, Map<String, Object> beforeSnapshot,
            Map<String, Object> afterSnapshot) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(task.getId())
                .projectId(task.getProjectId())
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .remark(remark)
                .build());
    }

    private Map<String, Object> taskSnapshot(ProjectProcessTaskDO task) {
        return taskSnapshot(task, task.getStatus(), task.getOwnerDeptId(), task.getOwnerUserId(),
                task.getProgressPercent(), task.getStartTime(), task.getFinishTime(), task.getRemark());
    }

    private Map<String, Object> supplementSnapshot(Long dispatchHistoryId, Long ownerDeptId, Long ownerUserId) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("dispatchHistoryId", dispatchHistoryId);
        snapshot.put("ownerDeptId", ownerDeptId);
        snapshot.put("ownerUserId", ownerUserId);
        return snapshot;
    }

    private Map<String, Object> historySupplementSnapshot(ProjectProcessTaskDO task, Long ownerDeptId,
            Long ownerUserId) {
        Map<String, Object> snapshot = taskSnapshot(task);
        snapshot.put("supplementOwnerDeptId", ownerDeptId);
        snapshot.put("supplementOwnerUserId", ownerUserId);
        return snapshot;
    }

    private Map<String, Object> withAdditionalLabor(Map<String, Object> snapshot, ProjectProcessLaborDO labor) {
        if (labor != null) {
            snapshot.put("additionalLaborAmount", labor.getAmount());
            snapshot.put("additionalLaborTaxRate", labor.getTaxRate());
            snapshot.put("netAdditionalLaborAmount", labor.getNetAmount());
        }
        return snapshot;
    }

    private Map<String, Object> taskSnapshotWithDispatchHistory(Long dispatchHistoryId, ProjectProcessTaskDO task,
            String status, Long ownerDeptId, Long ownerUserId, BigDecimal progressPercent, LocalDateTime startTime,
            LocalDateTime finishTime, String remark) {
        Map<String, Object> snapshot = taskSnapshot(task, status, ownerDeptId, ownerUserId, progressPercent,
                startTime, finishTime, remark);
        snapshot.put("dispatchHistoryId", dispatchHistoryId);
        return snapshot;
    }

    private Map<String, Object> taskSnapshot(ProjectProcessTaskDO task, String status, Long ownerDeptId,
            Long ownerUserId, BigDecimal progressPercent, LocalDateTime startTime, LocalDateTime finishTime,
            String remark) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", task.getId());
        snapshot.put("projectId", task.getProjectId());
        snapshot.put("templateId", task.getTemplateId());
        snapshot.put("templateItemId", task.getTemplateItemId());
        snapshot.put("processCode", task.getProcessCode());
        snapshot.put("processName", task.getProcessName());
        snapshot.put("sortNo", task.getSortNo());
        snapshot.put("weightPercent", task.getWeightPercent());
        snapshot.put("initialLaborAmount", task.getInitialLaborAmount());
        snapshot.put("taxRate", task.getTaxRate());
        snapshot.put("netInitialLaborAmount", task.getNetInitialLaborAmount());
        snapshot.put("ownerDeptId", ownerDeptId);
        snapshot.put("ownerUserId", ownerUserId);
        snapshot.put("status", status);
        snapshot.put("progressPercent", progressPercent);
        snapshot.put("startTime", startTime);
        snapshot.put("finishTime", finishTime);
        snapshot.put("customData", copySnapshotValue(task.getCustomData()));
        snapshot.put("remark", remark);
        return snapshot;
    }

    private Object copySnapshotValue(Object value) {
        if (value instanceof Map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            ((Map<?, ?>) value).forEach((key, item) -> copy.put(String.valueOf(key), copySnapshotValue(item)));
            return copy;
        }
        if (value instanceof List) {
            List<Object> copy = new ArrayList<>();
            ((List<?>) value).forEach(item -> copy.add(copySnapshotValue(item)));
            return copy;
        }
        return value;
    }

}
