package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectApplicationSubmittedEvent;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationApprovalProgressService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import lombok.extern.slf4j.Slf4j;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_STATUS_INVALID;

@Service
@Validated
@Slf4j
public class ProjectMaterialRequisitionServiceImpl implements ProjectMaterialRequisitionService {

    @Resource private ProjectMaterialRequisitionStockService requisitionStockService;
    @Resource private ProjectMaterialRequisitionPostingService postingService;
    @Resource private ProjectWarehouseService warehouseService;

    public static final String PROCESS_KEY = "project_material_requisition";
    private static final int MAX_BUSINESS_REASON_LENGTH = 1000;
    private static final int MAX_AUDIT_TEXT_LENGTH = 500;

    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectMaterialRequisitionOwnershipPolicy ownershipPolicy;
    @Resource
    private BpmProcessInstanceApi processInstanceApi;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectApplicationActionPolicy applicationActionPolicy;
    @Resource
    private ProjectApplicationApprovalProgressService approvalProgressService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMaterialRequisition(Long loginUserId, Long loginDeptId,
            ProjectMaterialRequisitionSaveReqVO createReqVO) {
        validateOperatorUserId(loginUserId);
        createReqVO.setApplicantUserId(loginUserId);
        createReqVO.setApplicantDeptId(loginDeptId);
        ownershipPolicy.validate(createReqVO);
        validateRequisitionNoUnique(null, createReqVO.getRequisitionNo());
        validateItemNotEmpty(createReqVO.getItems());
        List<ProjectMaterialRequisitionItemDO> items = buildItemList(null, createReqVO.getItems());
        requisitionStockService.validateAvailableStock(items, "领料申请保存");
        ProjectMaterialRequisitionDO requisition = BeanUtils.toBean(createReqVO, ProjectMaterialRequisitionDO.class);
        requisition.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        requisition.setVersionNo(1);
        requisition.setLatestFlag(true);
        try {
            requireSingleRowWrite("createMaterialRequisition.insertRequisition",
                    projectMaterialRequisitionMapper.insert(requisition));
        } catch (DuplicateKeyException error) {
            throw headerDuplicateFailure(error);
        }
        items.forEach(item -> item.setRequisitionId(requisition.getId()));
        insertItemsOrThrow("createMaterialRequisition.insertItems", items);
        projectCustomIndexService.refreshIndex(PROCESS_KEY, requisition.getId(), createReqVO.getCustomData());
        return requisition.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMyMaterialRequisition(Long loginUserId, Long loginDeptId,
            ProjectMaterialRequisitionSaveReqVO createReqVO) {
        return createMaterialRequisition(loginUserId, loginDeptId, createReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMaterialRequisition(Long loginUserId, ProjectMaterialRequisitionSaveReqVO updateReqVO) {
        validateOperatorUserId(loginUserId);
        ProjectMaterialRequisitionDO dbRequisition = validateMaterialRequisitionExistsForUpdate(updateReqVO.getId());
        applicationActionPolicy.assertOwner(loginUserId, dbRequisition.getCreator());
        updateMaterialRequisition(updateReqVO, dbRequisition);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMyMaterialRequisition(Long loginUserId,
            ProjectMaterialRequisitionSaveReqVO updateReqVO) {
        validateOperatorUserId(loginUserId);
        ProjectMaterialRequisitionDO dbRequisition =
                getMyMaterialRequisitionForUpdate(loginUserId, updateReqVO.getId());
        updateMaterialRequisition(updateReqVO, dbRequisition);
    }

    private void updateMaterialRequisition(ProjectMaterialRequisitionSaveReqVO updateReqVO,
            ProjectMaterialRequisitionDO dbRequisition) {
        ownershipPolicy.validate(updateReqVO);
        validateDraft(dbRequisition);
        validateLatest(dbRequisition);
        validateRequisitionNoUnique(updateReqVO.getId(), updateReqVO.getRequisitionNo());
        validateItemNotEmpty(updateReqVO.getItems());
        List<ProjectMaterialRequisitionItemDO> newItems = buildItemList(updateReqVO.getId(), updateReqVO.getItems());
        requisitionStockService.validateAvailableStock(newItems, "领料申请保存");
        ProjectMaterialRequisitionDO updateObj = BeanUtils.toBean(updateReqVO, ProjectMaterialRequisitionDO.class);
        updateObj.setAiRiskLevel(dbRequisition.getAiRiskLevel());
        updateObj.setApprovalStatus(dbRequisition.getApprovalStatus());
        updateObj.setProcessInstanceId(dbRequisition.getProcessInstanceId());
        updateObj.setRootApplyId(dbRequisition.getRootApplyId());
        updateObj.setParentApplyId(dbRequisition.getParentApplyId());
        updateObj.setVersionNo(dbRequisition.getVersionNo());
        updateObj.setLatestFlag(dbRequisition.getLatestFlag());
        updateObj.setApplicantUserId(dbRequisition.getApplicantUserId());
        updateObj.setApplicantDeptId(dbRequisition.getApplicantDeptId());
        updateObj.setPlanApprovalId(dbRequisition.getPlanApprovalId());
        try {
            requireSingleRowWrite("updateMaterialRequisition.updateRequisition",
                    projectMaterialRequisitionMapper.updateDraft(updateObj));
        } catch (DuplicateKeyException error) {
            throw headerDuplicateFailure(error);
        }
        List<ProjectMaterialRequisitionItemDO> oldItems =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(updateReqVO.getId());
        requireAffectedRows("updateMaterialRequisition.deleteItems",
                projectMaterialRequisitionItemMapper.deleteByRequisitionId(updateReqVO.getId()), oldItems.size());
        insertItemsOrThrow("updateMaterialRequisition.insertItems", newItems);
        projectCustomIndexService.refreshIndex(PROCESS_KEY, updateReqVO.getId(), updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMaterialRequisition(Long operatorUserId, Long id) {
        validateOperatorUserId(operatorUserId);
        ProjectMaterialRequisitionDO dbRequisition = validateMaterialRequisitionExistsForUpdate(id);
        applicationActionPolicy.assertOwner(operatorUserId, dbRequisition.getCreator());
        validateDraft(dbRequisition);
        validateLatest(dbRequisition);
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
        Map<String, Object> beforeSnapshot = buildRequisitionSnapshot(dbRequisition, items);
        requireAffectedRows("deleteMaterialRequisition.deleteItems",
                projectMaterialRequisitionItemMapper.deleteByRequisitionId(id), items.size());
        requireSingleRowWrite("deleteMaterialRequisition.deleteRequisition",
                projectMaterialRequisitionMapper.deleteById(id));
        projectCustomIndexService.deleteIndex(PROCESS_KEY, id);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>();
        afterSnapshot.put("id", id);
        afterSnapshot.put("deleted", true);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(id)
                .projectId(dbRequisition.getProjectId())
                .actionType("material_requisition_delete")
                .actionName("删除领料申请草稿")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawMyMaterialRequisition(Long loginUserId, Long id, String reason) {
        withdrawMaterialRequisition(loginUserId, id, reason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawMaterialRequisition(Long loginUserId, Long id, String reason) {
        validateOperatorUserId(loginUserId);
        String normalizedReason = validateRequiredReason(reason);
        ProjectMaterialRequisitionDO requisition = validateMaterialRequisitionExistsForUpdate(id);
        applicationActionPolicy.assertOwner(loginUserId, requisition.getCreator());
        validateLatest(requisition);
        validateWithdrawable(requisition);
        approvalProgressService.assertNoCompletedApprovalTask(requisition.getProcessInstanceId());
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
        Map<String, Object> beforeSnapshot = buildRequisitionSnapshot(requisition, items);
        processInstanceApi.cancelProcessInstanceByAdmin(loginUserId, requisition.getProcessInstanceId(),
                normalizedReason);
        updateRequisitionOrThrow("withdrawMaterialRequisition.updateStatus", ProjectMaterialRequisitionDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.WITHDRAWN.getStatus())
                .processInstanceId(requisition.getProcessInstanceId())
                .build());
        Map<String, Object> afterSnapshot = buildRequisitionSnapshot(requisition, items);
        afterSnapshot.put("approvalStatus", ProjectApprovalStatusEnum.WITHDRAWN.getStatus());
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(id)
                .projectId(requisition.getProjectId())
                .actionType("material_requisition_withdraw")
                .actionName("撤回领料申请")
                .reason(normalizedReason)
                .operatorUserId(loginUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitMaterialRequisition(Long userId, Long id,
            Map<String, List<Long>> startUserSelectAssignees) {
        validateOperatorUserId(userId);
        ProjectMaterialRequisitionDO requisition = validateMaterialRequisitionExistsForUpdate(id);
        applicationActionPolicy.assertOwner(userId, requisition.getCreator());
        validateLatest(requisition);
        if (isAlreadySubmitted(requisition)) {
            return;
        }
        submitMaterialRequisition(userId, requisition, startUserSelectAssignees);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitMyMaterialRequisition(Long loginUserId, Long id,
            Map<String, List<Long>> startUserSelectAssignees) {
        validateOperatorUserId(loginUserId);
        ProjectMaterialRequisitionDO requisition = getMyMaterialRequisitionForUpdate(loginUserId, id);
        validateLatest(requisition);
        if (isAlreadySubmitted(requisition)) {
            return;
        }
        submitMaterialRequisition(loginUserId, requisition, startUserSelectAssignees);
    }

    private String submitMaterialRequisition(Long userId, ProjectMaterialRequisitionDO requisition,
            Map<String, List<Long>> startUserSelectAssignees) {
        validateDraft(requisition);
        validateTextLength(requisition.getReason(), "reason", MAX_BUSINESS_REASON_LENGTH);
        Long id = requisition.getId();
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
        return submitMaterialRequisition(userId, requisition, items, startUserSelectAssignees);
    }

    private String submitMaterialRequisition(Long userId, ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items, Map<String, List<Long>> startUserSelectAssignees) {
        validateDraft(requisition);
        Long id = requisition.getId();
        validateItemNotEmpty(items);
        requisitionStockService.validateAvailableStock(items, "领料提交");
        Map<String, Object> beforeSnapshot = buildRequisitionSnapshot(requisition, items);
        String processInstanceId = processInstanceApi.createProcessInstance(userId,
                buildProcessReqDTO(requisition, items, startUserSelectAssignees));
        updateRequisitionOrThrow("submitMaterialRequisition.updateStatus",
                ProjectMaterialRequisitionDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId(processInstanceId)
                .build());
        applicationEventPublisher.publishEvent(new ProjectApplicationSubmittedEvent(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, id));
        Map<String, Object> afterSnapshot = buildRequisitionSnapshot(requisition, items);
        afterSnapshot.put("approvalStatus", ProjectApprovalStatusEnum.PROCESSING.getStatus());
        afterSnapshot.put("processInstanceId", processInstanceId);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(id)
                .projectId(requisition.getProjectId())
                .actionType("material_requisition_submit")
                .actionName("提交领料申请审批")
                .operatorUserId(userId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
        return processInstanceId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long changeMaterialRequisition(Long userId, ProjectMaterialRequisitionChangeReqVO changeReqVO) {
        validateOperatorUserId(userId);
        ProjectMaterialRequisitionDO requisition = validateMaterialRequisitionExistsForUpdate(changeReqVO.getId());
        applicationActionPolicy.assertOwner(userId, requisition.getCreator());
        String message = "领料申请变更：已关闭生效单变更，追加领料请另建申请";
        log.warn("{}，单据编号={}", message, requisition.getId());
        throw new ServiceException(BAD_REQUEST.getCode(), message);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveMaterialRequisition(Long id) {
        approveMaterialRequisition(id, cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveMaterialRequisition(Long id, Long operatorUserId) {
        ProjectMaterialRequisitionDO requisition = validateMaterialRequisitionExistsForUpdate(id);
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
        postingService.post(requisition, items, operatorUserId);
    }

    private List<ProjectMaterialRequisitionItemDO> buildItemList(Long requisitionId,
            List<ProjectMaterialRequisitionSaveReqVO.Item> items) {
        Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(
                items.stream().map(ProjectMaterialRequisitionSaveReqVO.Item::getWarehouseId)
                        .collect(Collectors.toList()), "领料申请明细");
        return items.stream().map(item -> {
            ProjectWarehouseDO warehouse = warehouses.get(item.getWarehouseId());
            ProjectMaterialDO material = validateMaterialExists(item.getMaterialId());
            BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
            ProjectMaterialRequisitionItemDO itemDO = BeanUtils.toBean(item, ProjectMaterialRequisitionItemDO.class);
            itemDO.setId(null);
            itemDO.setRequisitionId(requisitionId);
            itemDO.setWarehouseId(warehouse.getId());
            itemDO.setWarehouseCode(warehouse.getCode());
            itemDO.setWarehouseName(warehouse.getName());
            itemDO.setUnitPrice(unitPrice);
            itemDO.setAmount(calculateAmount(item.getQty(), unitPrice));
            return itemDO;
        }).collect(Collectors.toList());
    }

    private ProjectMaterialDO validateMaterialExists(Long materialId) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(materialId);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

    private ProjectMaterialRequisitionDO validateMaterialRequisitionExists(Long id) {
        ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionMapper.selectById(id);
        if (requisition == null) {
            throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        }
        return requisition;
    }

    private ProjectMaterialRequisitionDO validateMaterialRequisitionExistsForUpdate(Long id) {
        ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionMapper.selectByIdForUpdate(id);
        if (requisition == null) {
            throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        }
        return requisition;
    }

    private ProjectMaterialRequisitionDO getMyMaterialRequisitionForUpdate(Long loginUserId, Long id) {
        ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionMapper.selectByIdForUpdate(id);
        if (requisition == null) {
            throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        }
        applicationActionPolicy.assertOwner(loginUserId, requisition.getCreator());
        return requisition;
    }

    private void updateRequisitionOrThrow(String operation, ProjectMaterialRequisitionDO updateObj) {
        requireSingleRowWrite(operation, projectMaterialRequisitionMapper.updateById(updateObj));
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        requireAffectedRows(operation, actualRows, 1);
    }

    private void requireAffectedRows(String operation, int actualRows, int expectedRows) {
        if (actualRows != expectedRows) {
            throw persistenceWriteFailure(operation, actualRows, expectedRows);
        }
    }

    private void insertItemsOrThrow(String operation, List<ProjectMaterialRequisitionItemDO> items) {
        for (ProjectMaterialRequisitionItemDO item : items) {
            requireSingleRowWrite(operation, projectMaterialRequisitionItemMapper.insert(item));
        }
    }

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows, int expectedRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows);
    }

    private void validateDraft(ProjectMaterialRequisitionDO requisition) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.DRAFT.getStatus(), requisition.getApprovalStatus())
                || StrUtil.isNotBlank(requisition.getProcessInstanceId())) {
            throw exception(MATERIAL_REQUISITION_STATUS_INVALID);
        }
    }

    private void validateLatest(ProjectMaterialRequisitionDO requisition) {
        if (!Boolean.TRUE.equals(requisition.getLatestFlag())) {
            throw exception(MATERIAL_REQUISITION_STATUS_INVALID);
        }
    }

    private void validateWithdrawable(ProjectMaterialRequisitionDO requisition) {
        if ((ObjectUtil.notEqual(ProjectApprovalStatusEnum.SUBMITTED.getStatus(), requisition.getApprovalStatus())
                && ObjectUtil.notEqual(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                requisition.getApprovalStatus()))
                || StrUtil.isBlank(requisition.getProcessInstanceId())) {
            throw exception(MATERIAL_REQUISITION_STATUS_INVALID);
        }
    }

    private boolean isAlreadySubmitted(ProjectMaterialRequisitionDO requisition) {
        return (ObjectUtil.equal(ProjectApprovalStatusEnum.SUBMITTED.getStatus(), requisition.getApprovalStatus())
                || ObjectUtil.equal(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                requisition.getApprovalStatus()))
                && StrUtil.isNotBlank(requisition.getProcessInstanceId());
    }

    private RuntimeException headerDuplicateFailure(DuplicateKeyException error) {
        String reason = String.valueOf(error.getMostSpecificCause().getMessage());
        // 只识别单号唯一键；主键或其它唯一约束异常不能伪装为单号重复。
        if (!reason.matches("(?s).*for key ['`](?:project_material_requisition\\.)?uk_requisition_no['`]\\s*$")) {
            return error;
        }
        log.warn("领料申请保存失败：申请单号唯一约束冲突，原始原因={}", reason);
        return exception(MATERIAL_REQUISITION_NO_DUPLICATE);
    }

    private void validateRequisitionNoUnique(Long id, String requisitionNo) {
        ProjectMaterialRequisitionDO requisition =
                projectMaterialRequisitionMapper.selectByRequisitionNo(requisitionNo);
        if (requisition == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(requisition.getId(), id)) {
            throw exception(MATERIAL_REQUISITION_NO_DUPLICATE);
        }
    }

    private void validateItemNotEmpty(List<?> items) {
        if (CollUtil.isEmpty(items)) {
            throw exception(MATERIAL_REQUISITION_ITEM_EMPTY);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateTextLength(String text, String fieldName, int maxLength) {
        if (text != null && text.codePointCount(0, text.length()) > maxLength) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maxLength + " characters");
        }
    }

    private String validateRequiredReason(String reason) {
        if (StrUtil.isBlank(reason)) {
            throw new IllegalArgumentException("reason cannot be blank");
        }
        String normalizedReason = reason.trim();
        validateTextLength(normalizedReason, "reason", MAX_AUDIT_TEXT_LENGTH);
        return normalizedReason;
    }

    private Map<String, Object> buildRequisitionSnapshot(ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", requisition.getId());
        snapshot.put("rootApplyId", requisition.getRootApplyId());
        snapshot.put("parentApplyId", requisition.getParentApplyId());
        snapshot.put("versionNo", requisition.getVersionNo());
        snapshot.put("latestFlag", requisition.getLatestFlag());
        snapshot.put("requisitionNo", requisition.getRequisitionNo());
        snapshot.put("projectId", requisition.getProjectId());
        snapshot.put("planApprovalId", requisition.getPlanApprovalId());
        snapshot.put("applicantUserId", requisition.getApplicantUserId());
        snapshot.put("applicantDeptId", requisition.getApplicantDeptId());
        snapshot.put("reason", requisition.getReason());
        snapshot.put("processInstanceId", requisition.getProcessInstanceId());
        snapshot.put("approvalStatus", requisition.getApprovalStatus());
        snapshot.put("aiRiskLevel", requisition.getAiRiskLevel());
        snapshot.put("customData", deepCopyCustomData(requisition.getCustomData()));
        snapshot.put("items", buildItemSnapshots(items));
        return snapshot;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deepCopyCustomData(Map<String, Object> customData) {
        if (customData == null) {
            return null;
        }
        return (Map<String, Object>) deepCopyCustomDataValue(customData, new IdentityHashMap<>());
    }

    private Object deepCopyCustomDataValue(Object value,
            IdentityHashMap<Object, Boolean> activeContainers) {
        if (value == null || isImmutableCustomDataLeaf(value)) {
            return value;
        }
        if (!isSupportedCustomDataContainer(value)) {
            throw new IllegalStateException("Unsupported mutable customData type: " + value.getClass().getName());
        }
        if (activeContainers.put(value, Boolean.TRUE) != null) {
            throw new IllegalStateException("Cyclic customData container detected: " + value.getClass().getName());
        }
        try {
            if (value instanceof Map) {
                Map<Object, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    copy.put(deepCopyCustomDataValue(entry.getKey(), activeContainers),
                            deepCopyCustomDataValue(entry.getValue(), activeContainers));
                }
                return copy;
            }
            if (value instanceof List) {
                List<Object> copy = new ArrayList<>(((List<?>) value).size());
                for (Object item : (List<?>) value) {
                    copy.add(deepCopyCustomDataValue(item, activeContainers));
                }
                return copy;
            }
            if (value instanceof Set) {
                Set<Object> copy = new LinkedHashSet<>();
                for (Object item : (Set<?>) value) {
                    copy.add(deepCopyCustomDataValue(item, activeContainers));
                }
                return copy;
            }
            if (value instanceof Collection) {
                Collection<?> source = (Collection<?>) value;
                List<Object> copy = new ArrayList<>(source.size());
                for (Object item : source) {
                    copy.add(deepCopyCustomDataValue(item, activeContainers));
                }
                return copy;
            }
            return deepCopyCustomDataArray(value, activeContainers);
        } finally {
            activeContainers.remove(value);
        }
    }

    private Object deepCopyCustomDataArray(Object value,
            IdentityHashMap<Object, Boolean> activeContainers) {
        int length = Array.getLength(value);
        Class<?> componentType = value.getClass().getComponentType();
        Object copy = Array.newInstance(componentType, length);
        for (int index = 0; index < length; index++) {
            Object copiedItem = deepCopyCustomDataValue(Array.get(value, index), activeContainers);
            try {
                Array.set(copy, index, copiedItem);
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Unsupported customData array component type: "
                        + componentType.getName(), ex);
            }
        }
        return copy;
    }

    private boolean isSupportedCustomDataContainer(Object value) {
        return value instanceof Map || value instanceof Collection || value.getClass().isArray();
    }

    private boolean isImmutableCustomDataLeaf(Object value) {
        return value instanceof String
                || value instanceof Boolean
                || value instanceof Character
                || value instanceof Byte
                || value instanceof Short
                || value instanceof Integer
                || value instanceof Long
                || value instanceof Float
                || value instanceof Double
                || value instanceof BigInteger
                || value instanceof BigDecimal
                || value instanceof Enum
                || value instanceof UUID
                || value.getClass().getName().startsWith("java.time.");
    }

    private List<Map<String, Object>> buildItemSnapshots(List<ProjectMaterialRequisitionItemDO> items) {
        if (items == null) {
            return Collections.emptyList();
        }
        return items.stream().map(item -> {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("id", item.getId());
            snapshot.put("requisitionId", item.getRequisitionId());
            snapshot.put("materialId", item.getMaterialId());
            snapshot.put("warehouseId", item.getWarehouseId());
            snapshot.put("warehouseCode", item.getWarehouseCode());
            snapshot.put("warehouseName", item.getWarehouseName());
            snapshot.put("qty", item.getQty());
            snapshot.put("unitPrice", item.getUnitPrice());
            snapshot.put("amount", item.getAmount());
            snapshot.put("remark", item.getRemark());
            return snapshot;
        }).collect(Collectors.toList());
    }

    private BpmProcessInstanceCreateReqDTO buildProcessReqDTO(ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items, Map<String, List<Long>> startUserSelectAssignees) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("materialRequisitionId", requisition.getId());
        variables.put("requisitionNo", requisition.getRequisitionNo());
        variables.put("projectId", requisition.getProjectId());
        variables.put("applicantUserId", requisition.getApplicantUserId());
        variables.put("applicantDeptId", requisition.getApplicantDeptId());
        variables.put("itemCount", items.size());
        variables.put("totalAmount", items.stream()
                .map(ProjectMaterialRequisitionItemDO::getAmount)
                .map(this::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        variables.put("aiRiskLevel", requisition.getAiRiskLevel());
        BpmProcessInstanceCreateReqDTO reqDTO = new BpmProcessInstanceCreateReqDTO();
        reqDTO.setProcessDefinitionKey(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey());
        reqDTO.setVariables(variables);
        reqDTO.setBusinessKey(String.valueOf(requisition.getId()));
        reqDTO.setStartUserSelectAssignees(startUserSelectAssignees);
        return reqDTO;
    }

    private BigDecimal calculateAmount(BigDecimal qty, BigDecimal unitPrice) {
        return defaultDecimal(qty).multiply(defaultDecimal(unitPrice)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultUnitPrice(BigDecimal unitPrice, BigDecimal referencePrice) {
        return unitPrice != null ? unitPrice : defaultDecimal(referencePrice);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    @Override
    public ProjectMaterialRequisitionDO getMaterialRequisition(Long id) {
        return projectMaterialRequisitionMapper.selectById(id);
    }

    @Override
    public ProjectMaterialRequisitionDO getMyMaterialRequisition(Long loginUserId, Long id) {
        ProjectMaterialRequisitionDO requisition =
                projectMaterialRequisitionMapper.selectByIdAndApplicantUserId(id, loginUserId);
        if (requisition == null) {
            throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        }
        return requisition;
    }

    @Override
    public ProjectMaterialRequisitionDO validateMaterialRequisition(Long id) {
        return validateMaterialRequisitionExists(id);
    }

    @Override
    public List<ProjectMaterialRequisitionItemDO> getMaterialRequisitionItemList(Long requisitionId) {
        return projectMaterialRequisitionItemMapper.selectListByRequisitionId(requisitionId);
    }

    @Override
    public List<ProjectMaterialRequisitionDO> getMaterialRequisitionVersionChain(Long id) {
        ProjectMaterialRequisitionDO requisition = validateMaterialRequisitionExists(id);
        Long rootApplyId = requisition.getRootApplyId() != null ? requisition.getRootApplyId() : requisition.getId();
        return projectMaterialRequisitionMapper.selectVersionChain(rootApplyId);
    }

    @Override
    public List<ProjectMaterialRequisitionDO> getMyMaterialRequisitionVersionChain(Long loginUserId, Long id) {
        ProjectMaterialRequisitionDO requisition = getMyMaterialRequisition(loginUserId, id);
        Long rootApplyId = requisition.getRootApplyId() != null ? requisition.getRootApplyId() : requisition.getId();
        return projectMaterialRequisitionMapper.selectVersionChain(rootApplyId);
    }

    @Override
    public PageResult<ProjectMaterialRequisitionDO> getMaterialRequisitionPage(
            ProjectMaterialRequisitionPageReqVO pageReqVO) {
        return projectMaterialRequisitionMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<ProjectMaterialRequisitionDO> getMyMaterialRequisitionPage(Long loginUserId,
            ProjectMaterialRequisitionPageReqVO pageReqVO) {
        pageReqVO.setApplicantUserId(loginUserId);
        pageReqVO.setApplicantDeptId(null);
        return projectMaterialRequisitionMapper.selectPage(pageReqVO);
    }

}
