package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import lombok.extern.slf4j.Slf4j;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_PROCESS_NOT_ASSIGNED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_PROCESS_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_STATUS_INVALID;

@Service
@Slf4j
@Validated
public class ProjectWorkReportServiceImpl implements ProjectWorkReportService {

    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessTaskService projectProcessTaskService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectWorkReportQuantityService quantityService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWorkReport(ProjectWorkReportSaveReqVO createReqVO) {
        normalizeRequestId(createReqVO);
        Long replayId = resolveReplay(createReqVO);
        if (replayId != null) {
            return replayId;
        }
        ProjectProcessTaskDO task = validateReportableProcessTask(createReqVO.getProcessTaskId());
        return createWorkReport(createReqVO, task, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMyWorkReport(Long loginUserId, Long loginDeptId, ProjectWorkReportSaveReqVO createReqVO) {
        createReqVO.setReportUserId(loginUserId);
        createReqVO.setReportDeptId(loginDeptId);
        normalizeRequestId(createReqVO);
        Long replayId = resolveReplay(createReqVO);
        if (replayId != null) {
            return replayId;
        }
        ProjectProcessTaskDO task = validateReportableProcessTask(createReqVO.getProcessTaskId());
        if (!loginUserId.equals(task.getOwnerUserId())) {
            throw exception(WORK_REPORT_PROCESS_NOT_ASSIGNED);
        }
        return createWorkReport(createReqVO, task, loginUserId, loginDeptId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMyWorkReport(Long loginUserId, Long loginDeptId,
                                   ProjectWorkReportSaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw exception(WORK_REPORT_NOT_EXISTS);
        }
        ProjectWorkReportDO snapshot = projectWorkReportMapper.selectById(updateReqVO.getId());
        if (snapshot == null || !Objects.equals(snapshot.getReportUserId(), loginUserId)) {
            throw exception(WORK_REPORT_NOT_EXISTS);
        }
        if (!ProjectWorkReportStatusEnum.NORMAL.getStatus().equals(snapshot.getStatus())) {
            throw exception(WORK_REPORT_STATUS_INVALID);
        }
        ProjectProcessTaskDO task = validateReportableProcessTask(snapshot.getProcessTaskId());
        ProjectWorkReportDO existing = projectWorkReportMapper.selectByIdForUpdate(updateReqVO.getId());
        if (existing == null || !Objects.equals(existing.getReportUserId(), loginUserId)) {
            throw exception(WORK_REPORT_NOT_EXISTS);
        }
        if (!ProjectWorkReportStatusEnum.NORMAL.getStatus().equals(existing.getStatus())) {
            throw exception(WORK_REPORT_STATUS_INVALID);
        }
        if (!Objects.equals(loginUserId, task.getOwnerUserId())) {
            throw exception(WORK_REPORT_PROCESS_NOT_ASSIGNED);
        }

        BigDecimal progress = quantityService.calculateAfterWrite(task, existing.getId(), updateReqVO.getCompletedQty());
        ProjectWorkReportDO update = BeanUtils.toBean(updateReqVO, ProjectWorkReportDO.class);
        update.setWorkHours(null); // 不接受客户端工时，也不覆盖历史工时。
        update.setProgressPercent(progress);
        update.setId(existing.getId());
        update.setRequestId(existing.getRequestId());
        update.setProjectId(existing.getProjectId());
        update.setProcessTaskId(existing.getProcessTaskId());
        update.setReportUserId(existing.getReportUserId());
        update.setReportDeptId(existing.getReportDeptId());
        update.setStatus(existing.getStatus());
        int updatedRows = projectWorkReportMapper.updateById(update);
        if (updatedRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=update work report"
                    + ", actualRows=" + updatedRows + ", expectedRows=1");
        }
        updatedRows = projectProcessTaskMapper.updateById(ProjectProcessTaskDO.builder()
                .id(task.getId())
                .progressPercent(progress)
                .build());
        if (updatedRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=update work report process task"
                    + ", actualRows=" + updatedRows + ", expectedRows=1");
        }
        projectProcessTaskService.recalculateProjectProgress(task.getProjectId());

        Map<String, Object> beforeSnapshot = new LinkedHashMap<>();
        beforeSnapshot.put("reportId", existing.getId());
        beforeSnapshot.put("projectId", existing.getProjectId());
        beforeSnapshot.put("processTaskId", existing.getProcessTaskId());
        beforeSnapshot.put("reportDate", existing.getReportDate());
        beforeSnapshot.put("completedQty", existing.getCompletedQty());
        beforeSnapshot.put("progressPercent", existing.getProgressPercent());
        Map<String, Object> afterSnapshot = new LinkedHashMap<>();
        afterSnapshot.put("reportId", existing.getId());
        afterSnapshot.put("projectId", existing.getProjectId());
        afterSnapshot.put("processTaskId", existing.getProcessTaskId());
        afterSnapshot.put("reportDate", updateReqVO.getReportDate());
        afterSnapshot.put("completedQty", update.getCompletedQty());
        afterSnapshot.put("progressPercent", progress);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_work_report")
                .bizId(existing.getId())
                .projectId(existing.getProjectId())
                .actionType("work_report_update")
                .actionName("编辑工作汇报")
                .operatorUserId(loginUserId)
                .operatorDeptId(loginDeptId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
        log.info("数量报工更正成功：工序编号={}，报工编号={}，本次数量={}，工序进度={}",
                task.getId(), existing.getId(), update.getCompletedQty(), progress);
    }

    private Long createWorkReport(ProjectWorkReportSaveReqVO createReqVO, ProjectProcessTaskDO task,
                                  Long operatorUserId, Long operatorDeptId) {
        if (createReqVO.getRequestId() != null) {
            ProjectWorkReportDO replay = executeIgnore(() -> projectWorkReportMapper
                    .selectByRequestIdForUpdate(createReqVO.getRequestId()));
            if (replay != null) return requireSameRequest(replay, createReqVO);
        }
        BigDecimal progress = quantityService.calculateAfterWrite(task, null, createReqVO.getCompletedQty());
        ProjectWorkReportDO workReport = BeanUtils.toBean(createReqVO, ProjectWorkReportDO.class);
        workReport.setWorkHours(null);
        workReport.setProgressPercent(progress);
        workReport.setProjectId(task.getProjectId());
        workReport.setStatus(ProjectWorkReportStatusEnum.NORMAL.getStatus());
        try {
            if (projectWorkReportMapper.insert(workReport) != 1) {
                throw new IllegalStateException("数量报工保存失败：报工记录未写入");
            }
        } catch (DuplicateKeyException ex) {
            if (createReqVO.getRequestId() == null || !isRequestIdDuplicate(ex)) {
                throw ex;
            }
            ProjectWorkReportDO concurrent = executeIgnore(() -> projectWorkReportMapper
                    .selectByRequestIdForUpdate(createReqVO.getRequestId()));
            if (concurrent == null) {
                throw ex;
            }
            return requireSameRequest(concurrent, createReqVO);
        }

        int updatedRows = projectProcessTaskMapper.updateById(ProjectProcessTaskDO.builder()
                .id(task.getId())
                .progressPercent(progress)
                .build());
        if (updatedRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=update work report process task"
                    + ", actualRows=" + updatedRows + ", expectedRows=1");
        }
        projectProcessTaskService.recalculateProjectProgress(task.getProjectId());
        if (operatorUserId != null) {
            Map<String, Object> afterSnapshot = new LinkedHashMap<>();
            afterSnapshot.put("reportId", workReport.getId());
            afterSnapshot.put("projectId", task.getProjectId());
            afterSnapshot.put("processTaskId", task.getId());
            afterSnapshot.put("reportDate", createReqVO.getReportDate());
            afterSnapshot.put("completedQty", workReport.getCompletedQty());
            afterSnapshot.put("progressPercent", progress);
            projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode("project_work_report")
                    .bizId(workReport.getId())
                    .projectId(task.getProjectId())
                    .actionType("work_report_create")
                    .actionName("创建工作汇报")
                    .operatorUserId(operatorUserId)
                    .operatorDeptId(operatorDeptId)
                    .beforeSnapshot(Collections.emptyMap())
                    .afterSnapshot(afterSnapshot)
                    .build());
        }
        log.info("数量报工保存成功：工序编号={}，报工编号={}，本次数量={}，工序进度={}",
                task.getId(), workReport.getId(), workReport.getCompletedQty(), progress);
        return workReport.getId();
    }

    private void normalizeRequestId(ProjectWorkReportSaveReqVO createReqVO) {
        createReqVO.setRequestId(StringUtils.trimToNull(createReqVO.getRequestId()));
    }

    private Long resolveReplay(ProjectWorkReportSaveReqVO createReqVO) {
        if (createReqVO.getRequestId() == null) {
            return null;
        }
        ProjectWorkReportDO existing = executeIgnore(
                () -> projectWorkReportMapper.selectByRequestId(createReqVO.getRequestId()));
        return existing == null ? null : requireSameRequest(existing, createReqVO);
    }

    private Long requireSameRequest(ProjectWorkReportDO existing, ProjectWorkReportSaveReqVO request) {
        if (!Objects.equals(existing.getProcessTaskId(), request.getProcessTaskId())
                || !Objects.equals(existing.getReportUserId(), request.getReportUserId())
                || !Objects.equals(existing.getReportDeptId(), request.getReportDeptId())
                || !Objects.equals(existing.getReportDate(), request.getReportDate())
                || !sameNumber(existing.getCompletedQty(), request.getCompletedQty())
                || !Objects.equals(existing.getReportContent(), request.getReportContent())
                || !Objects.equals(existing.getProblemDesc(), request.getProblemDesc())
                || !Objects.equals(existing.getNextPlan(), request.getNextPlan())
                || !Objects.equals(existing.getAttachmentUrls(), request.getAttachmentUrls())
                || !Objects.equals(existing.getCustomData(), request.getCustomData())) {
            throw exception(WORK_REPORT_IDEMPOTENCY_CONFLICT);
        }
        return existing.getId();
    }

    private boolean isRequestIdDuplicate(DuplicateKeyException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (StringUtils.containsIgnoreCase(cause.getMessage(), "uk_work_report_request_id")) {
                return true;
            }
        }
        return false;
    }

    private boolean sameNumber(BigDecimal left, BigDecimal right) {
        return left == null ? right == null : right != null && left.compareTo(right) == 0;
    }

    @Override
    public PageResult<ProjectWorkReportDO> getWorkReportPage(ProjectWorkReportPageReqVO pageReqVO) {
        return projectWorkReportMapper.selectPage(pageReqVO);
    }

    @Override
    public ProjectWorkReportDO getWorkReport(Long id) {
        ProjectWorkReportDO workReport = projectWorkReportMapper.selectById(id);
        if (workReport == null) {
            throw exception(WORK_REPORT_NOT_EXISTS);
        }
        return workReport;
    }

    @Override
    public PageResult<ProjectWorkReportDO> getMyWorkReportPage(Long loginUserId, ProjectWorkReportPageReqVO pageReqVO) {
        return projectWorkReportMapper.selectMyPage(loginUserId, pageReqVO);
    }

    @Override
    public ProjectWorkReportDO getMyWorkReport(Long loginUserId, Long id) {
        ProjectWorkReportDO workReport = projectWorkReportMapper.selectByIdAndReportUserId(id, loginUserId);
        if (workReport == null) {
            throw exception(WORK_REPORT_NOT_EXISTS);
        }
        return workReport;
    }

    private ProjectProcessTaskDO validateReportableProcessTask(Long processTaskId) {
        ProjectProcessTaskDO snapshot = projectProcessTaskMapper.selectById(processTaskId);
        if (snapshot == null) throw exception(PROCESS_TASK_NOT_EXISTS);
        if (projectBaseMapper.selectByIdForProcessFlowForUpdate(snapshot.getProjectId()) == null) {
            throw exception(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);
        }
        ProjectProcessTaskDO task = projectProcessTaskMapper.selectByIdForUpdate(processTaskId);
        if (task == null) {
            throw exception(PROCESS_TASK_NOT_EXISTS);
        }
        if (!ProjectProcessStatusEnum.IN_PROGRESS.getStatus().equals(task.getStatus())) {
            log.warn("数量报工失败：工序不在进行中，工序编号={}，状态={}", processTaskId, task.getStatus());
            throw exception(WORK_REPORT_PROCESS_STATUS_INVALID);
        }
        return task;
    }

}
