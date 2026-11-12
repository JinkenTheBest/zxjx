package cn.iocoder.yudao.module.project.service.process;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_NEXT_OWNER_MISSING;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_REJECT_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_REVIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_TASK_NOT_ADJACENT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_OPERATOR_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;

@Service
@Validated
public class ProjectProcessHandoverServiceImpl implements ProjectProcessHandoverService {

    private static final int OPERATION_TEXT_MAX_LENGTH = 500;
    private static final BigDecimal FINISHED_PROGRESS = new BigDecimal("100.0000");
    private static final String OBJECT_CODE = "project_process_handover_review";

    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessProgressService projectProcessProgressService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submit(Long previousTaskId, Long submitterUserId, List<String> attachmentUrls, String remark) {
        validateTaskOperatorUserId(submitterUserId);
        String normalizedRemark = normalizeOptionalOperationText(remark);
        ProjectProcessTaskDO previousTask = validateTaskForUpdate(previousTaskId);
        if (ObjectUtil.notEqual(previousTask.getOwnerUserId(), submitterUserId)) {
            throw exception(PROCESS_TASK_OPERATOR_UNAUTHORIZED);
        }
        if (isTaskStatus(previousTask, ProjectProcessStatusEnum.PENDING_REVIEW)
                && projectProcessHandoverReviewMapper
                .selectPendingByRelatedTaskIdForProcessFlow(previousTaskId) != null) {
            throw exception(PROCESS_HANDOVER_DUPLICATE);
        }
        if (!isTaskStatus(previousTask, ProjectProcessStatusEnum.IN_PROGRESS)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }

        ProjectProcessTaskDO nextTask = projectProcessTaskMapper.selectNextTask(previousTask);
        validateAdjacentTask(previousTask, nextTask);
        if (nextTask.getOwnerUserId() == null) {
            throw exception(PROCESS_HANDOVER_NEXT_OWNER_MISSING);
        }

        ProjectProcessHandoverReviewDO latestReview = projectProcessHandoverReviewMapper
                .selectLatestByTaskPairForProcessFlow(previousTask.getId(), nextTask.getId());
        int nextReviewRound = latestReview == null || latestReview.getReviewRound() == null
                ? 1 : latestReview.getReviewRound() + 1;
        ProjectProcessHandoverReviewDO review = ProjectProcessHandoverReviewDO.builder()
                .projectId(previousTask.getProjectId())
                .previousTaskId(previousTask.getId())
                .nextTaskId(nextTask.getId())
                .reviewRound(nextReviewRound)
                .status(ProjectProcessHandoverStatusEnum.PENDING.getStatus())
                .submittedBy(submitterUserId)
                .submittedAt(LocalDateTime.now())
                .reviewerUserId(nextTask.getOwnerUserId())
                .attachmentUrls(attachmentUrls)
                .remark(normalizedRemark)
                .build();
        int insertedRows;
        try {
            insertedRows = projectProcessHandoverReviewMapper.insert(review);
        } catch (DuplicateKeyException ex) {
            throw exception(PROCESS_HANDOVER_DUPLICATE);
        }
        requireSingleRowWrite("submit.insertReview", insertedRows);
        int updatedTaskRows = projectProcessTaskMapper.updateById(ProjectProcessTaskDO.builder()
                .id(previousTask.getId())
                .status(ProjectProcessStatusEnum.PENDING_REVIEW.getStatus())
                .build());
        requireSingleRowWrite("submit.updatePreviousTask", updatedTaskRows);
        return review.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long reviewId, Long reviewerUserId, String remark) {
        validateReviewerUserId(reviewerUserId);
        String normalizedRemark = normalizeOptionalOperationText(remark);
        ProjectProcessHandoverReviewDO reviewSnapshot = validatePendingReview(reviewId, reviewerUserId);
        validateProjectProducingForUpdate(reviewSnapshot.getProjectId());
        ProjectProcessTaskDO previousTask = validateTaskForUpdate(reviewSnapshot.getPreviousTaskId());
        validateReviewProjectTaskUnchanged(reviewSnapshot, previousTask);
        ProjectProcessHandoverReviewDO review = validatePendingReviewForUpdate(reviewId, reviewerUserId);
        validateReviewTaskUnchanged(reviewSnapshot, review);
        validateTaskPendingReview(previousTask);

        LocalDateTime now = LocalDateTime.now();
        int updatedReviewRows = projectProcessHandoverReviewMapper.updateById(ProjectProcessHandoverReviewDO.builder()
                .id(review.getId())
                .status(ProjectProcessHandoverStatusEnum.APPROVED.getStatus())
                .reviewedAt(now)
                .reviewRemark(normalizedRemark)
                .build());
        requireSingleRowWrite("approve.updateReview", updatedReviewRows);
        ProjectProcessTaskDO taskUpdate = ProjectProcessTaskDO.builder()
                .id(previousTask.getId())
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .progressPercent(FINISHED_PROGRESS)
                .finishTime(now)
                .build();
        taskUpdate.setUpdater(String.valueOf(reviewerUserId));
        int updatedTaskRows = projectProcessTaskMapper.updateForHandoverReview(taskUpdate);
        requireSingleRowWrite("approve.updatePreviousTask", updatedTaskRows);
        projectProcessProgressService.recalculateProjectProgress(previousTask.getProjectId());
        createHandoverOperationLog(review, "handover_approve", "工序交接通过", reviewerUserId, null,
                normalizedRemark,
                handoverSnapshot(review, previousTask),
                handoverSnapshot(review, ProjectProcessHandoverStatusEnum.APPROVED.getStatus(), now,
                        review.getRejectReason(), normalizedRemark, previousTask,
                        ProjectProcessStatusEnum.FINISHED.getStatus(), FINISHED_PROGRESS, now));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long reviewId, Long reviewerUserId, String reason) {
        validateReviewerUserId(reviewerUserId);
        String normalizedReason = normalizeRejectReason(reason);
        ProjectProcessHandoverReviewDO reviewSnapshot = validatePendingReview(reviewId, reviewerUserId);
        validateProjectProducingForUpdate(reviewSnapshot.getProjectId());
        ProjectProcessTaskDO previousTask = validateTaskForUpdate(reviewSnapshot.getPreviousTaskId());
        validateReviewProjectTaskUnchanged(reviewSnapshot, previousTask);
        ProjectProcessHandoverReviewDO review = validatePendingReviewForUpdate(reviewId, reviewerUserId);
        validateReviewTaskUnchanged(reviewSnapshot, review);
        validateTaskPendingReview(previousTask);

        LocalDateTime now = LocalDateTime.now();
        int updatedReviewRows = projectProcessHandoverReviewMapper.updateById(ProjectProcessHandoverReviewDO.builder()
                .id(review.getId())
                .status(ProjectProcessHandoverStatusEnum.REJECTED.getStatus())
                .reviewedAt(now)
                .rejectReason(normalizedReason)
                .build());
        requireSingleRowWrite("reject.updateReview", updatedReviewRows);
        ProjectProcessTaskDO taskUpdate = ProjectProcessTaskDO.builder()
                .id(previousTask.getId())
                .status(ProjectProcessStatusEnum.IN_PROGRESS.getStatus())
                .build();
        taskUpdate.setUpdater(String.valueOf(reviewerUserId));
        int updatedTaskRows = projectProcessTaskMapper.updateForHandoverReview(taskUpdate);
        requireSingleRowWrite("reject.updatePreviousTask", updatedTaskRows);
        createHandoverOperationLog(review, "handover_reject", "工序交接驳回", reviewerUserId, normalizedReason,
                null,
                handoverSnapshot(review, previousTask),
                handoverSnapshot(review, ProjectProcessHandoverStatusEnum.REJECTED.getStatus(), now,
                        normalizedReason, review.getReviewRemark(), previousTask,
                        ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), previousTask.getProgressPercent(),
                        previousTask.getFinishTime()));
    }

    @Override
    public void validatePreviousTaskApproved(Long previousTaskId, Long nextTaskId) {
        ProjectProcessHandoverReviewDO review = projectProcessHandoverReviewMapper
                .selectLatestByTaskPairForProcessFlow(previousTaskId, nextTaskId);
        if (review == null || ObjectUtil.notEqual(review.getStatus(),
                ProjectProcessHandoverStatusEnum.APPROVED.getStatus())) {
            throw exception0(PROCESS_HANDOVER_STATUS_INVALID.getCode(), "上一工序未审核通过");
        }
    }

    @Override
    public ProjectProcessHandoverReviewDO getHandoverReview(Long id, Long loginUserId) {
        ProjectProcessHandoverReviewDO review = projectProcessHandoverReviewMapper.selectById(id);
        if (review == null) {
            throw exception(PROCESS_HANDOVER_REVIEW_NOT_EXISTS);
        }
        if (ObjectUtil.notEqual(review.getReviewerUserId(), loginUserId)) {
            throw exception(PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED);
        }
        return review;
    }

    @Override
    public PageResult<ProjectProcessHandoverReviewDO> getHandoverReviewPage(Long loginUserId,
            ProjectProcessHandoverPageReqVO pageReqVO) {
        return projectProcessHandoverReviewMapper.selectScopedPage(loginUserId, pageReqVO);
    }

    @Override
    public ProjectProcessHandoverReviewDO getManagementReview(Long id) {
        ProjectProcessHandoverReviewDO review = projectProcessHandoverReviewMapper.selectById(id);
        if (review == null) {
            throw exception(PROCESS_HANDOVER_REVIEW_NOT_EXISTS);
        }
        return review;
    }

    @Override
    public PageResult<ProjectProcessHandoverReviewDO> getManagementPage(ProjectProcessHandoverPageReqVO reqVO) {
        return projectProcessHandoverReviewMapper.selectManagementPage(reqVO);
    }

    private ProjectProcessTaskDO validateTaskForUpdate(Long taskId) {
        ProjectProcessTaskDO task = projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(taskId);
        if (task == null) {
            throw exception(PROCESS_TASK_NOT_EXISTS);
        }
        return task;
    }

    private void validateProjectProducingForUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForHandoverReviewForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if (!ObjectUtil.equal(project.getStatus(), ProjectMainStatusEnum.PRODUCING.getStatus())) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private void validateReviewProjectTaskUnchanged(ProjectProcessHandoverReviewDO reviewSnapshot,
            ProjectProcessTaskDO previousTask) {
        if (ObjectUtil.notEqual(reviewSnapshot.getProjectId(), previousTask.getProjectId())) {
            throw exception(PROCESS_HANDOVER_STATUS_INVALID);
        }
    }

    private ProjectProcessHandoverReviewDO validatePendingReviewForUpdate(Long reviewId, Long reviewerUserId) {
        return validatePendingReview(projectProcessHandoverReviewMapper.selectByIdForUpdate(reviewId), reviewerUserId);
    }

    private ProjectProcessHandoverReviewDO validatePendingReview(Long reviewId, Long reviewerUserId) {
        return validatePendingReview(projectProcessHandoverReviewMapper.selectById(reviewId), reviewerUserId);
    }

    private ProjectProcessHandoverReviewDO validatePendingReview(ProjectProcessHandoverReviewDO review,
            Long reviewerUserId) {
        if (review == null) {
            throw exception(PROCESS_HANDOVER_REVIEW_NOT_EXISTS);
        }
        if (!isReviewStatus(review, ProjectProcessHandoverStatusEnum.PENDING)) {
            throw exception(PROCESS_HANDOVER_STATUS_INVALID);
        }
        if (ObjectUtil.notEqual(review.getReviewerUserId(), reviewerUserId)) {
            throw exception(PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED);
        }
        return review;
    }

    private void validateReviewTaskUnchanged(ProjectProcessHandoverReviewDO reviewSnapshot,
            ProjectProcessHandoverReviewDO review) {
        if (ObjectUtil.notEqual(reviewSnapshot.getProjectId(), review.getProjectId())
                || ObjectUtil.notEqual(reviewSnapshot.getPreviousTaskId(), review.getPreviousTaskId())
                || ObjectUtil.notEqual(reviewSnapshot.getNextTaskId(), review.getNextTaskId())) {
            throw exception(PROCESS_HANDOVER_STATUS_INVALID);
        }
    }

    private void validateTaskPendingReview(ProjectProcessTaskDO task) {
        if (!isTaskStatus(task, ProjectProcessStatusEnum.PENDING_REVIEW)) {
            throw exception(PROCESS_TASK_STATUS_INVALID);
        }
    }

    private void validateAdjacentTask(ProjectProcessTaskDO previousTask, ProjectProcessTaskDO nextTask) {
        if (nextTask == null
                || ObjectUtil.notEqual(previousTask.getProjectId(), nextTask.getProjectId())
                || compareTaskOrder(previousTask, nextTask) >= 0) {
            throw exception(PROCESS_HANDOVER_TASK_NOT_ADJACENT);
        }
    }

    private int compareTaskOrder(ProjectProcessTaskDO left, ProjectProcessTaskDO right) {
        int sortNoComparison = left.getSortNo().compareTo(right.getSortNo());
        return sortNoComparison != 0 ? sortNoComparison : left.getId().compareTo(right.getId());
    }

    private boolean isTaskStatus(ProjectProcessTaskDO task, ProjectProcessStatusEnum status) {
        return ObjectUtil.equal(task.getStatus(), status.getStatus());
    }

    private boolean isReviewStatus(ProjectProcessHandoverReviewDO review,
            ProjectProcessHandoverStatusEnum status) {
        return ObjectUtil.equal(review.getStatus(), status.getStatus());
    }

    private String normalizeOptionalOperationText(String value) {
        String normalizedValue = StrUtil.trim(value);
        if (normalizedValue != null
                && normalizedValue.codePointCount(0, normalizedValue.length()) > OPERATION_TEXT_MAX_LENGTH) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        return normalizedValue;
    }

    private void validateTaskOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw exception(PROCESS_TASK_OPERATOR_UNAUTHORIZED);
        }
    }

    private void validateReviewerUserId(Long reviewerUserId) {
        if (reviewerUserId == null) {
            throw exception(PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED);
        }
    }

    private String normalizeRejectReason(String reason) {
        String normalizedReason = normalizeOptionalOperationText(reason);
        if (StrUtil.isBlank(normalizedReason)) {
            throw exception(PROCESS_HANDOVER_REJECT_REASON_REQUIRED);
        }
        return normalizedReason;
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=1");
        }
    }

    private void createHandoverOperationLog(ProjectProcessHandoverReviewDO review, String actionType,
            String actionName, Long operatorUserId, String reason, String remark,
            Map<String, Object> beforeSnapshot, Map<String, Object> afterSnapshot) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(review.getId())
                .projectId(review.getProjectId())
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .remark(remark)
                .build());
    }

    private Map<String, Object> handoverSnapshot(ProjectProcessHandoverReviewDO review,
            ProjectProcessTaskDO previousTask) {
        return handoverSnapshot(review, review.getStatus(), review.getReviewedAt(), review.getRejectReason(),
                review.getReviewRemark(), previousTask, previousTask.getStatus(), previousTask.getProgressPercent(),
                previousTask.getFinishTime());
    }

    private Map<String, Object> handoverSnapshot(ProjectProcessHandoverReviewDO review, String status,
            LocalDateTime reviewedAt, String rejectReason, String reviewRemark, ProjectProcessTaskDO previousTask,
            String previousTaskStatus, BigDecimal previousTaskProgressPercent, LocalDateTime previousTaskFinishTime) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", review.getId());
        snapshot.put("projectId", review.getProjectId());
        snapshot.put("previousTaskId", review.getPreviousTaskId());
        snapshot.put("nextTaskId", review.getNextTaskId());
        snapshot.put("reviewRound", review.getReviewRound());
        snapshot.put("status", status);
        snapshot.put("submittedBy", review.getSubmittedBy());
        snapshot.put("submittedAt", review.getSubmittedAt());
        snapshot.put("reviewerUserId", review.getReviewerUserId());
        snapshot.put("reviewedAt", reviewedAt);
        snapshot.put("rejectReason", rejectReason);
        snapshot.put("attachmentUrls", review.getAttachmentUrls());
        snapshot.put("remark", review.getRemark());
        snapshot.put("reviewRemark", reviewRemark);
        snapshot.put("previousTaskOwnerDeptId", previousTask.getOwnerDeptId());
        snapshot.put("previousTaskOwnerUserId", previousTask.getOwnerUserId());
        snapshot.put("previousTaskStatus", previousTaskStatus);
        snapshot.put("previousTaskProgressPercent", previousTaskProgressPercent);
        snapshot.put("previousTaskFinishTime", previousTaskFinishTime);
        return snapshot;
    }

}
