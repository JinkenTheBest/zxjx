package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyServiceImpl;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_STATUS_INVALID;

@Service
@lombok.extern.slf4j.Slf4j
@Validated
public class ProjectApplicationApprovalServiceImpl implements ProjectApplicationApprovalService {

    private static final int MAX_OPERATION_LOG_REASON_LENGTH = 500;

    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;
    @Resource
    private ProjectCostLedgerService projectCostLedgerService;
    @Resource
    private ProjectStatsService projectStatsService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveCostApply(String processInstanceId, Long operatorUserId, String originalReason) {
        validateOperatorUserId(operatorUserId);
        validateOriginalReasonLength(originalReason);
        ProjectCostApplyDO costApply = validateCostApplyByProcessInstanceIdForUpdate(processInstanceId);
        if (ObjectUtil.equal(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), costApply.getApprovalStatus())) {
            return;
        }
        validateApprovalCanBeApproved(costApply.getApprovalStatus(), COST_APPLY_STATUS_INVALID);
        Map<String, Object> beforeSnapshot = buildCostApplyApprovalSnapshot(costApply,
                costApply.getApprovalStatus());
        int updatedRows = projectCostApplyMapper.updateById(ProjectCostApplyDO.builder()
                .id(costApply.getId())
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .processInstanceId(costApply.getProcessInstanceId())
                .build());
        validateUpdatedExactlyOne("approveCostApply.updateStatus", updatedRows);
        costApply.setApprovalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus());
        projectCostLedgerService.createFromCostApply(costApply);
        projectStatsService.recalculateAll(costApply.getProjectId());
        createApprovalOperationLog(ProjectCostApplyServiceImpl.PROCESS_KEY, costApply.getId(),
                costApply.getProjectId(), "cost_apply_approve", "费用申请审批通过", operatorUserId,
                originalReason, beforeSnapshot, buildCostApplyApprovalSnapshot(costApply,
                        ProjectApprovalStatusEnum.CONFIRMED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectCostApply(String processInstanceId, Long operatorUserId, String originalReason) {
        validateOperatorUserId(operatorUserId);
        validateRejectReason(originalReason);
        ProjectCostApplyDO costApply = validateCostApplyByProcessInstanceIdForUpdate(processInstanceId);
        if (ObjectUtil.equal(ProjectApprovalStatusEnum.REJECTED.getStatus(), costApply.getApprovalStatus())) {
            return;
        }
        validateApprovalCanBeRejected(costApply.getApprovalStatus(), COST_APPLY_STATUS_INVALID);
        Map<String, Object> beforeSnapshot = buildCostApplyApprovalSnapshot(costApply,
                costApply.getApprovalStatus());
        int updatedRows = projectCostApplyMapper.updateById(ProjectCostApplyDO.builder()
                .id(costApply.getId())
                .approvalStatus(ProjectApprovalStatusEnum.REJECTED.getStatus())
                .processInstanceId(costApply.getProcessInstanceId())
                .build());
        validateUpdatedExactlyOne("rejectCostApply.updateStatus", updatedRows);
        createApprovalOperationLog(ProjectCostApplyServiceImpl.PROCESS_KEY, costApply.getId(),
                costApply.getProjectId(), "cost_apply_reject", "费用申请审批驳回", operatorUserId,
                originalReason, beforeSnapshot, buildCostApplyApprovalSnapshot(costApply,
                        ProjectApprovalStatusEnum.REJECTED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveMaterialRequisition(String processInstanceId, Long operatorUserId, String originalReason) {
        try {
            if (operatorUserId == null || operatorUserId <= 0) {
                throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400, "领料审批失败：实际操作人缺失或无效");
            }
            validateOriginalReasonLength(originalReason);
            ProjectMaterialRequisitionDO requisition = validateMaterialRequisitionByProcessInstanceIdForUpdate(processInstanceId);
            if (ObjectUtil.equal(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), requisition.getApprovalStatus())) {
                projectMaterialRequisitionService.approveMaterialRequisition(requisition.getId(), operatorUserId);
                return;
            }
            validateApprovalCanBeApproved(requisition.getApprovalStatus(), MATERIAL_REQUISITION_STATUS_INVALID);
            Map<String, Object> beforeSnapshot = buildMaterialRequisitionApprovalSnapshot(requisition, requisition.getApprovalStatus());
            projectMaterialRequisitionService.approveMaterialRequisition(requisition.getId(), operatorUserId);
            requisition.setApprovalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus());
            createApprovalOperationLog(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY, requisition.getId(),
                    requisition.getProjectId(), "material_requisition_approve", "领料申请审批通过", operatorUserId,
                    originalReason, beforeSnapshot, buildMaterialRequisitionApprovalSnapshot(requisition,
                            ProjectApprovalStatusEnum.CONFIRMED.getStatus()));
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException error) {
            log.warn("领料审批失败：流程={}，原因={}", processInstanceId, error.getMessage());
            if (error.getMessage().startsWith("领料审批失败：") || error.getMessage().startsWith("批次FIFO出库失败：")) throw error;
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(error.getCode(),
                    "领料审批失败：原单不存在、不可访问或状态不允许批准");
        } catch (RuntimeException error) {
            log.error("领料审批失败：批准或审批日志写入异常，流程={}", processInstanceId, error);
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,
                    "领料审批失败：批准或审批日志处理未完成，已取消本次操作");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectMaterialRequisition(String processInstanceId, Long operatorUserId, String originalReason) {
        validateOperatorUserId(operatorUserId);
        validateRejectReason(originalReason);
        ProjectMaterialRequisitionDO requisition =
                validateMaterialRequisitionByProcessInstanceIdForUpdate(processInstanceId);
        if (ObjectUtil.equal(ProjectApprovalStatusEnum.REJECTED.getStatus(), requisition.getApprovalStatus())) {
            return;
        }
        validateApprovalCanBeRejected(requisition.getApprovalStatus(), MATERIAL_REQUISITION_STATUS_INVALID);
        Map<String, Object> beforeSnapshot = buildMaterialRequisitionApprovalSnapshot(requisition,
                requisition.getApprovalStatus());
        int updatedRows = projectMaterialRequisitionMapper.updateById(ProjectMaterialRequisitionDO.builder()
                .id(requisition.getId())
                .approvalStatus(ProjectApprovalStatusEnum.REJECTED.getStatus())
                .processInstanceId(requisition.getProcessInstanceId())
                .build());
        validateUpdatedExactlyOne("rejectMaterialRequisition.updateStatus", updatedRows);
        createApprovalOperationLog(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY, requisition.getId(),
                requisition.getProjectId(), "material_requisition_reject", "领料申请审批驳回", operatorUserId,
                originalReason, beforeSnapshot, buildMaterialRequisitionApprovalSnapshot(requisition,
                        ProjectApprovalStatusEnum.REJECTED.getStatus()));
    }

    private Map<String, Object> buildCostApplyApprovalSnapshot(ProjectCostApplyDO costApply,
            String approvalStatus) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", costApply.getId());
        snapshot.put("rootApplyId", costApply.getRootApplyId());
        snapshot.put("versionNo", costApply.getVersionNo());
        snapshot.put("applyNo", costApply.getApplyNo());
        snapshot.put("projectId", costApply.getProjectId());
        snapshot.put("amount", costApply.getAmount());
        snapshot.put("taxRate", costApply.getTaxRate());
        snapshot.put("netAmount", costApply.getNetAmount());
        snapshot.put("effectiveAmount", costApply.getEffectiveAmount());
        snapshot.put("processInstanceId", costApply.getProcessInstanceId());
        snapshot.put("approvalStatus", approvalStatus);
        return snapshot;
    }

    private Map<String, Object> buildMaterialRequisitionApprovalSnapshot(ProjectMaterialRequisitionDO requisition,
            String approvalStatus) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", requisition.getId());
        snapshot.put("rootApplyId", requisition.getRootApplyId());
        snapshot.put("versionNo", requisition.getVersionNo());
        snapshot.put("requisitionNo", requisition.getRequisitionNo());
        snapshot.put("projectId", requisition.getProjectId());
        snapshot.put("reason", requisition.getReason());
        snapshot.put("processInstanceId", requisition.getProcessInstanceId());
        snapshot.put("approvalStatus", approvalStatus);
        return snapshot;
    }

    private void createApprovalOperationLog(String objectCode, Long bizId, Long projectId, String actionType,
            String actionName, Long operatorUserId, String originalReason, Map<String, Object> beforeSnapshot,
            Map<String, Object> afterSnapshot) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(objectCode)
                .bizId(bizId)
                .projectId(projectId)
                .actionType(actionType)
                .actionName(actionName)
                .reason(originalReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateRejectReason(String originalReason) {
        if (StrUtil.isBlank(originalReason)) {
            throw new IllegalArgumentException("reason cannot be blank");
        }
        validateOriginalReasonLength(originalReason);
    }

    private void validateOriginalReasonLength(String originalReason) {
        if (originalReason != null
                && originalReason.codePointCount(0, originalReason.length()) > MAX_OPERATION_LOG_REASON_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 characters");
        }
    }

    private ProjectCostApplyDO validateCostApplyByProcessInstanceIdForUpdate(String processInstanceId) {
        ProjectCostApplyDO costApply = projectCostApplyMapper.selectByProcessInstanceIdForUpdate(processInstanceId);
        if (costApply == null) {
            throw exception(COST_APPLY_NOT_EXISTS);
        }
        return costApply;
    }

    private ProjectMaterialRequisitionDO validateMaterialRequisitionByProcessInstanceIdForUpdate(
            String processInstanceId) {
        ProjectMaterialRequisitionDO requisition =
                projectMaterialRequisitionMapper.selectByProcessInstanceIdForUpdate(processInstanceId);
        if (requisition == null) {
            throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        }
        return requisition;
    }

    private void validateApprovalCanBeApproved(String approvalStatus,
            cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.PROCESSING.getStatus(), approvalStatus)
                && ObjectUtil.notEqual(ProjectApprovalStatusEnum.APPROVED.getStatus(), approvalStatus)) {
            throw exception(errorCode);
        }
    }

    private void validateApprovalCanBeRejected(String approvalStatus,
            cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.PROCESSING.getStatus(), approvalStatus)) {
            throw exception(errorCode);
        }
    }

    private void validateUpdatedExactlyOne(String operation, int updatedRows) {
        if (updatedRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + updatedRows + ", expectedRows=1");
        }
    }

}
