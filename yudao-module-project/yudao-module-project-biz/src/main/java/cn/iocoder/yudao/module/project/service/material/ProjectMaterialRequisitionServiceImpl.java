package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectApplicationSubmittedEvent;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationApprovalProgressService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectMaterialRequisitionServiceImpl implements ProjectMaterialRequisitionService {

    @Resource private ProjectUnifiedStockService unifiedStockService;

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
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private BpmProcessInstanceApi processInstanceApi;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectPlanApprovalGateService projectPlanApprovalGateService;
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
        validateProjectExistsForWrite(createReqVO.getProjectId());
        validateRequisitionNoUnique(null, createReqVO.getRequisitionNo());
        validateItemNotEmpty(createReqVO.getItems());
        ProjectMaterialRequisitionDO requisition = BeanUtils.toBean(createReqVO, ProjectMaterialRequisitionDO.class);
        requisition.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        requisition.setVersionNo(1);
        requisition.setLatestFlag(true);
        requireSingleRowWrite("createMaterialRequisition.insertRequisition",
                projectMaterialRequisitionMapper.insert(requisition));
        List<ProjectMaterialRequisitionItemDO> items = buildItemList(requisition.getId(), createReqVO.getItems());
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
        if (updateReqVO.getPlanApprovalId() == null) {
            updateReqVO.setPlanApprovalId(dbRequisition.getPlanApprovalId());
        }
        updateMaterialRequisition(updateReqVO, dbRequisition);
    }

    private void updateMaterialRequisition(ProjectMaterialRequisitionSaveReqVO updateReqVO,
            ProjectMaterialRequisitionDO dbRequisition) {
        validateProjectExistsForWrite(updateReqVO.getProjectId());
        validateDraft(dbRequisition);
        validateLatest(dbRequisition);
        validateRequisitionNoUnique(updateReqVO.getId(), updateReqVO.getRequisitionNo());
        validateItemNotEmpty(updateReqVO.getItems());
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
        requireSingleRowWrite("updateMaterialRequisition.updateRequisition",
                projectMaterialRequisitionMapper.updateById(updateObj));
        List<ProjectMaterialRequisitionItemDO> oldItems =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(updateReqVO.getId());
        requireAffectedRows("updateMaterialRequisition.deleteItems",
                projectMaterialRequisitionItemMapper.deleteByRequisitionId(updateReqVO.getId()), oldItems.size());
        List<ProjectMaterialRequisitionItemDO> newItems = buildItemList(updateReqVO.getId(), updateReqVO.getItems());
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
        submitMaterialRequisition(userId, requisition, startUserSelectAssignees, true);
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
        submitMaterialRequisition(loginUserId, requisition, startUserSelectAssignees, true);
    }

    private String submitMaterialRequisition(Long userId, ProjectMaterialRequisitionDO requisition,
            Map<String, List<Long>> startUserSelectAssignees, boolean writeSubmitLog) {
        validateDraft(requisition);
        validateTextLength(requisition.getReason(), "reason", MAX_BUSINESS_REASON_LENGTH);
        Long id = requisition.getId();
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
        return submitMaterialRequisition(userId, requisition, items, startUserSelectAssignees, writeSubmitLog);
    }

    private String submitMaterialRequisition(Long userId, ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items, Map<String, List<Long>> startUserSelectAssignees,
            boolean writeSubmitLog) {
        validateDraft(requisition);
        projectPlanApprovalGateService.validateApprovedPlan(requisition.getProjectId(), requisition.getPlanApprovalId());
        Long id = requisition.getId();
        validateItemNotEmpty(items);
        Map<String, Object> beforeSnapshot = buildRequisitionSnapshot(requisition, items);
        String processInstanceId = processInstanceApi.createProcessInstance(userId,
                buildProcessReqDTO(requisition, items, startUserSelectAssignees));
        updateRequisitionOrThrow(writeSubmitLog ? "submitMaterialRequisition.updateStatus"
                        : "changeMaterialRequisition.updateSuccessorStatus",
                ProjectMaterialRequisitionDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId(processInstanceId)
                .build());
        applicationEventPublisher.publishEvent(new ProjectApplicationSubmittedEvent(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, id));
        if (writeSubmitLog) {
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
        }
        return processInstanceId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long changeMaterialRequisition(Long userId, ProjectMaterialRequisitionChangeReqVO changeReqVO) {
        validateOperatorUserId(userId);
        validateTextLength(changeReqVO.getReason(), "reason", MAX_BUSINESS_REASON_LENGTH);
        if (changeReqVO.getItems() != null) {
            changeReqVO.getItems().forEach(item ->
                    validateTextLength(item.getRemark(), "remark", MAX_AUDIT_TEXT_LENGTH));
        }
        ProjectMaterialRequisitionDO oldRequisition = validateMaterialRequisitionExistsForUpdate(changeReqVO.getId());
        applicationActionPolicy.assertOwner(userId, oldRequisition.getCreator());
        validateLatest(oldRequisition);
        validateApprovedForChange(oldRequisition);
        validateRequisitionNoUnique(null, changeReqVO.getRequisitionNo());
        validateItemNotEmpty(changeReqVO.getItems());
        List<ProjectMaterialRequisitionItemDO> oldItems =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(oldRequisition.getId());
        List<ProjectMaterialRequisitionItemDO> newItems = buildItemList(null, changeReqVO.getItems());
        Map<String, Object> beforeSnapshot = buildVersionChangeBeforeSnapshot(oldRequisition, oldItems);

        updateRequisitionOrThrow("changeMaterialRequisition.supersedeSource",
                ProjectMaterialRequisitionDO.builder()
                .id(oldRequisition.getId())
                .approvalStatus(ProjectApprovalStatusEnum.SUPERSEDED.getStatus())
                .processInstanceId(oldRequisition.getProcessInstanceId())
                .latestFlag(false)
                .build());

        ProjectMaterialRequisitionDO newRequisition = BeanUtils.toBean(changeReqVO,
                ProjectMaterialRequisitionDO.class);
        newRequisition.setId(null);
        newRequisition.setProjectId(oldRequisition.getProjectId());
        newRequisition.setApplicantUserId(oldRequisition.getApplicantUserId());
        newRequisition.setApplicantDeptId(oldRequisition.getApplicantDeptId());
        newRequisition.setRootApplyId(resolveRootApplyId(oldRequisition));
        newRequisition.setParentApplyId(oldRequisition.getId());
        newRequisition.setVersionNo(resolveNextVersionNo(oldRequisition));
        newRequisition.setLatestFlag(true);
        newRequisition.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        newRequisition.setProcessInstanceId(null);
        requireSingleRowWrite("changeMaterialRequisition.insertSuccessor",
                projectMaterialRequisitionMapper.insert(newRequisition));
        newItems.forEach(item -> item.setRequisitionId(newRequisition.getId()));
        insertItemsOrThrow("changeMaterialRequisition.insertItems", newItems);
        projectCustomIndexService.refreshIndex(PROCESS_KEY, newRequisition.getId(), changeReqVO.getCustomData());
        String successorProcessInstanceId = submitMaterialRequisition(userId, newRequisition, newItems,
                changeReqVO.getStartUserSelectAssignees(), false);
        Map<String, Object> afterSnapshot = buildVersionChangeAfterSnapshot(oldRequisition, oldItems,
                newRequisition, newItems, successorProcessInstanceId);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(PROCESS_KEY)
                .bizId(oldRequisition.getId())
                .projectId(oldRequisition.getProjectId())
                .actionType("material_requisition_change")
                .actionName("变更领料申请")
                .operatorUserId(userId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
        return newRequisition.getId();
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
        List<ProjectStockLedgerDO> existingLedgers = projectStockLedgerMapper.selectListByBiz(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, id);
        if (CollUtil.isNotEmpty(existingLedgers)) {
            List<ProjectMaterialRequisitionItemDO> items =
                    projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
            validateExistingApprovalLedgersComplete(id, items, existingLedgers);
            if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.CONFIRMED.getStatus(),
                    requisition.getApprovalStatus())) {
                updateRequisitionOrThrow("approveMaterialRequisition.repairStatus",
                        ProjectMaterialRequisitionDO.builder()
                        .id(id)
                        .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                        .processInstanceId(requisition.getProcessInstanceId())
                        .build());
            }
            return;
        }
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.PROCESSING.getStatus(), requisition.getApprovalStatus())
                && ObjectUtil.notEqual(ProjectApprovalStatusEnum.APPROVED.getStatus(),
                requisition.getApprovalStatus())) {
            throw exception(MATERIAL_REQUISITION_STATUS_INVALID);
        }
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionItemMapper.selectListByRequisitionId(id);
        validateItemNotEmpty(items);
        List<ProjectMaterialRequisitionItemDO> orderedItems = new ArrayList<>(items);
        orderedItems.sort(Comparator.comparing(ProjectMaterialRequisitionItemDO::getMaterialId)
                .thenComparing(item -> item.getId() == null ? Long.MIN_VALUE : item.getId()));
        for (ProjectMaterialRequisitionItemDO item : orderedItems) {
            outboundMaterial(requisition, item, operatorUserId);
        }
        ProjectMaterialRequisitionDO updateObj = ProjectMaterialRequisitionDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .processInstanceId(requisition.getProcessInstanceId())
                .build();
        updateRequisitionOrThrow("approveMaterialRequisition.confirmStatus", updateObj);
    }

    private void outboundMaterial(ProjectMaterialRequisitionDO requisition, ProjectMaterialRequisitionItemDO item,
            Long operatorUserId) {
        if (item.getId() == null) {
            throw new IllegalStateException("approveMaterialRequisition item id cannot be null: requisitionId="
                    + requisition.getId());
        }
        ProjectMaterialDO material = projectMaterialMapper.selectByIdForUpdate(item.getMaterialId());
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        BigDecimal qty = defaultDecimal(item.getQty());
        BigDecimal beforeQty = defaultDecimal(material.getCurrentStock());
        BigDecimal beforeAvailableQty = defaultDecimal(material.getAvailableStock());
        if (beforeQty.compareTo(qty) < 0 || beforeAvailableQty.compareTo(qty) < 0) {
            throw exception(MATERIAL_STOCK_NOT_ENOUGH);
        }
        BigDecimal afterQty = beforeQty.subtract(qty);
        BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
        material.setCurrentStock(afterQty);
        material.setAvailableStock(beforeAvailableQty.subtract(qty));
        requireSingleRowWrite("approveMaterialRequisition.updateMaterial",
                projectMaterialMapper.updateById(material));
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                .materialId(item.getMaterialId())
                .projectId(requisition.getProjectId())
                .bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION)
                .bizNo(requisition.getRequisitionNo())
                .bizId(requisition.getId())
                .bizItemId(item.getId())
                .direction("out")
                .changeQty(qty.negate())
                .beforeQty(beforeQty)
                .afterQty(afterQty)
                .beforeAvailableQty(beforeAvailableQty)
                .afterAvailableQty(beforeAvailableQty.subtract(qty))
                .unitPrice(unitPrice)
                .amount(defaultAmount(item.getAmount(), item.getQty(), unitPrice))
                .idempotencyKey(PROCESS_KEY + ":" + requisition.getId() + ":" + item.getId())
                .build();
        ProjectMaterialDO beforeStock = ProjectMaterialDO.builder()
                .currentStock(beforeQty).availableStock(beforeAvailableQty).build();
        unifiedStockService.recordMaterialChange(beforeStock, material, ledger);
        ProjectStockLedgerAudit.fillOperator(ledger, operatorUserId);
        ledger.setCreateTime(LocalDateTime.now());
        requireSingleRowWrite("approveMaterialRequisition.insertStockLedger",
                projectStockLedgerMapper.insert(ledger));
    }

    private void validateExistingApprovalLedgersComplete(Long requisitionId,
            List<ProjectMaterialRequisitionItemDO> items, List<ProjectStockLedgerDO> ledgers) {
        if (CollUtil.isEmpty(items)) {
            throwIncompleteApprovalLedgers(requisitionId, 0, ledgers.size());
        }
        if (items.size() == 1 && ledgers.size() == 1 && ledgers.get(0).getBizItemId() == null) {
            return;
        }
        Map<Long, Long> expectedMaterialByItemId = new HashMap<>();
        for (ProjectMaterialRequisitionItemDO item : items) {
            if (item.getId() == null || item.getMaterialId() == null
                    || expectedMaterialByItemId.containsKey(item.getId())) {
                throwIncompleteApprovalLedgers(requisitionId, items.size(), ledgers.size());
            }
            expectedMaterialByItemId.put(item.getId(), item.getMaterialId());
        }
        Set<Long> ledgerItemIds = new LinkedHashSet<>();
        for (ProjectStockLedgerDO ledger : ledgers) {
            Long bizItemId = ledger.getBizItemId();
            if (bizItemId == null || !ledgerItemIds.add(bizItemId)
                    || !expectedMaterialByItemId.containsKey(bizItemId)
                    || ObjectUtil.notEqual(expectedMaterialByItemId.get(bizItemId), ledger.getMaterialId())) {
                throwIncompleteApprovalLedgers(requisitionId, items.size(), ledgers.size());
            }
        }
        if (ledgerItemIds.size() != expectedMaterialByItemId.size()) {
            throwIncompleteApprovalLedgers(requisitionId, items.size(), ledgers.size());
        }
    }

    private void throwIncompleteApprovalLedgers(Long requisitionId, int itemCount, int ledgerCount) {
        throw new IllegalStateException("approveMaterialRequisition found incomplete or inconsistent stock ledgers: "
                + "requisitionId=" + requisitionId + ", itemCount=" + itemCount + ", ledgerCount=" + ledgerCount);
    }

    private List<ProjectMaterialRequisitionItemDO> buildItemList(Long requisitionId,
            List<ProjectMaterialRequisitionSaveReqVO.Item> items) {
        return items.stream().map(item -> {
            ProjectMaterialDO material = validateMaterialExists(item.getMaterialId());
            BigDecimal unitPrice = defaultUnitPrice(item.getUnitPrice(), material.getReferencePrice());
            ProjectMaterialRequisitionItemDO itemDO = BeanUtils.toBean(item, ProjectMaterialRequisitionItemDO.class);
            itemDO.setId(null);
            itemDO.setRequisitionId(requisitionId);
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

    private ProjectBaseDO validateProjectExistsForWrite(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForApplicationForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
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

    private void validateApprovedForChange(ProjectMaterialRequisitionDO requisition) {
        if ((ObjectUtil.notEqual(ProjectApprovalStatusEnum.APPROVED.getStatus(), requisition.getApprovalStatus())
                && ObjectUtil.notEqual(ProjectApprovalStatusEnum.CONFIRMED.getStatus(),
                requisition.getApprovalStatus())) || StrUtil.isBlank(requisition.getProcessInstanceId())) {
            throw exception(MATERIAL_REQUISITION_STATUS_INVALID);
        }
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

    private Map<String, Object> buildVersionChangeBeforeSnapshot(ProjectMaterialRequisitionDO source,
            List<ProjectMaterialRequisitionItemDO> sourceItems) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        putPrefixedRequisitionSnapshot(snapshot, "source", source, sourceItems,
                source.getApprovalStatus(), source.getProcessInstanceId(), source.getLatestFlag());
        return snapshot;
    }

    private Map<String, Object> buildVersionChangeAfterSnapshot(ProjectMaterialRequisitionDO source,
            List<ProjectMaterialRequisitionItemDO> sourceItems, ProjectMaterialRequisitionDO successor,
            List<ProjectMaterialRequisitionItemDO> successorItems, String successorProcessInstanceId) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        putPrefixedRequisitionSnapshot(snapshot, "source", source, sourceItems,
                ProjectApprovalStatusEnum.SUPERSEDED.getStatus(), source.getProcessInstanceId(), false);
        putPrefixedRequisitionSnapshot(snapshot, "successor", successor, successorItems,
                ProjectApprovalStatusEnum.PROCESSING.getStatus(), successorProcessInstanceId, true);
        return snapshot;
    }

    private void putPrefixedRequisitionSnapshot(Map<String, Object> snapshot, String prefix,
            ProjectMaterialRequisitionDO requisition, List<ProjectMaterialRequisitionItemDO> items,
            String approvalStatus, String processInstanceId, Boolean latestFlag) {
        snapshot.put(prefix + "Id", requisition.getId());
        snapshot.put(prefix + "RootApplyId", requisition.getRootApplyId());
        snapshot.put(prefix + "ParentApplyId", requisition.getParentApplyId());
        snapshot.put(prefix + "VersionNo", requisition.getVersionNo());
        snapshot.put(prefix + "LatestFlag", latestFlag);
        snapshot.put(prefix + "RequisitionNo", requisition.getRequisitionNo());
        snapshot.put(prefix + "ProjectId", requisition.getProjectId());
        snapshot.put(prefix + "PlanApprovalId", requisition.getPlanApprovalId());
        snapshot.put(prefix + "ApplicantUserId", requisition.getApplicantUserId());
        snapshot.put(prefix + "ApplicantDeptId", requisition.getApplicantDeptId());
        snapshot.put(prefix + "Reason", requisition.getReason());
        snapshot.put(prefix + "ProcessInstanceId", processInstanceId);
        snapshot.put(prefix + "ApprovalStatus", approvalStatus);
        snapshot.put(prefix + "AiRiskLevel", requisition.getAiRiskLevel());
        snapshot.put(prefix + "CustomData", deepCopyCustomData(requisition.getCustomData()));
        snapshot.put(prefix + "Items", buildItemSnapshots(items));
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

    private Long resolveRootApplyId(ProjectMaterialRequisitionDO requisition) {
        return requisition.getRootApplyId() != null ? requisition.getRootApplyId() : requisition.getId();
    }

    private Integer resolveNextVersionNo(ProjectMaterialRequisitionDO requisition) {
        return (requisition.getVersionNo() != null ? requisition.getVersionNo() : 1) + 1;
    }

    private BigDecimal calculateAmount(BigDecimal qty, BigDecimal unitPrice) {
        return defaultDecimal(qty).multiply(defaultDecimal(unitPrice)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultUnitPrice(BigDecimal unitPrice, BigDecimal referencePrice) {
        return unitPrice != null ? unitPrice : defaultDecimal(referencePrice);
    }

    private BigDecimal defaultAmount(BigDecimal amount, BigDecimal qty, BigDecimal unitPrice) {
        if (amount != null) {
            return amount;
        }
        return calculateAmount(qty, unitPrice);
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
