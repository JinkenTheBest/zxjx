package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptServiceFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOutputCostAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationChargeMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationLossMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;

@Service
@Validated
public class ProjectOutsourcingReconciliationServiceImpl implements ProjectOutsourcingReconciliationService {

    private static final String OBJECT_CODE = "project_outsourcing_reconciliation";
    private static final String BUSINESS_TYPE = "OUTSOURCING_RECONCILIATION";
    private static final String COST_SOURCE_TYPE = "outsourcing_reconciliation";
    private static final String DRAFT = "DRAFT";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String REVERSED = "REVERSED";
    private static final String PENDING_RECONCILIATION = "PENDING_RECONCILIATION";
    private static final String RECONCILED = "RECONCILED";
    private static final String PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED";
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String RELEASED = "RELEASED";
    private static final String OTHER_ADJUSTMENT = "OTHER_ADJUSTMENT";
    private static final String PROCESSED_OUTPUT = "PROCESSED_OUTPUT";
    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");
    private static final BigDecimal ZERO_QUANTITY = new BigDecimal("0.0000");

    @Resource private ProjectOutsourcingReconciliationMapper reconciliationMapper;
    @Resource private ProjectOutsourcingReconciliationChargeMapper chargeMapper;
    @Resource private ProjectOutsourcingReconciliationLossMapper lossMapper;
    @Resource private ProjectOutsourcingReconciliationCancelSnapshotMapper cancelSnapshotMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Resource private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource private ProjectOutsourcingOutputCostAllocationMapper outputCostAllocationMapper;
    @Resource private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Resource private ProjectStockLedgerMapper stockLedgerMapper;
    @Resource private ProjectCostLedgerMapper costLedgerMapper;
    @Resource private ProjectOperationLogMapper operationLogMapper;
    @Resource private ProjectOutsourcingReconciliationDedupCoordinator dedupCoordinator;
    @Resource private ProjectOutsourcingReconciliationPostingPlanner postingPlanner;
    @Resource private ProjectOutsourcingReconciliationLedgerCoordinator ledgerCoordinator;
    @Resource private ProjectStatsService projectStatsService;
    @Resource private ProjectOutsourcingReconciliationPolicy reconciliationPolicy;
    @Resource private ProjectOutsourcingReconciliationSnapshotAssembler snapshotAssembler;
    @Resource private ProjectOutsourcingStatePolicy statePolicy;
    @Resource private ProjectOperationLogService operationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReconciliation(ProjectOutsourcingReconciliationCreateDTO request, Long operatorUserId) {
        reconciliationPolicy.normalizeCreate(request, operatorUserId);
        requireVisibleOrder(request.getOrderId());
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginCreate(request, operatorUserId);
        if (dedupCoordinator.isCompleted(command)) {
            requireVisible(command.getResultId());
            return command.getResultId();
        }
        if (reconciliationMapper.selectByReconciliationNo(request.getReconciliationNo()) != null) {
            throw exception(OUTSOURCING_RECONCILIATION_NO_DUPLICATE);
        }
        ProjectOutsourcingOrderDO order = requireLockedOrder(request.getOrderId());
        reconciliationPolicy.requireDraftableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        reconciliationPolicy.validateLossInputs(request.getLosses(), indexItems(orderItems));
        ProjectOutsourcingReconciliationDO reconciliation = ProjectOutsourcingReconciliationDO.builder()
                .reconciliationNo(request.getReconciliationNo()).orderId(order.getId())
                .projectId(order.getProjectId()).status(DRAFT).activeSlot(1)
                .serviceGrossAmount(ZERO_MONEY).serviceNetAmount(ZERO_MONEY).serviceTaxAmount(ZERO_MONEY)
                .companyLossCost(ZERO_MONEY).vendorLossDeduction(ZERO_MONEY)
                .adjustmentAmount(request.getAdjustmentAmount()).payableAmount(ZERO_MONEY)
                .remark(request.getRemark()).build();
        reconciliation.setTenantId(TenantContextHolder.getRequiredTenantId());
        try {
            requireSingleRow(reconciliationMapper.insert(reconciliation));
            requireGeneratedId(reconciliation.getId());
            persistDraftChildren(reconciliation.getId(), request.getLosses(),
                    request.getAdjustmentAmount(), request.getAdjustmentReason());
        } catch (DuplicateKeyException duplicate) {
            throw mapReconciliationDuplicate(duplicate);
        }
        List<ProjectOutsourcingReconciliationLossDO> persistedLosses =
                lossMapper.selectListByReconciliationId(reconciliation.getId());
        List<ProjectOutsourcingReconciliationChargeDO> persistedCharges =
                chargeMapper.selectListByReconciliationId(reconciliation.getId());
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> persistedSnapshots =
                cancelSnapshotMapper.selectListByReconciliationId(reconciliation.getId());
        createLog(reconciliation, "outsourcing_reconciliation_create", "Create outsourcing reconciliation",
                null, operatorUserId, Collections.emptyMap(),
                snapshotAssembler.snapshot(reconciliation, persistedLosses, persistedCharges, persistedSnapshots));
        dedupCoordinator.complete(command, reconciliation.getId(), DRAFT);
        return reconciliation.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReconciliation(ProjectOutsourcingReconciliationUpdateDTO request, Long operatorUserId) {
        reconciliationPolicy.normalizeUpdate(request, operatorUserId);
        ProjectOutsourcingReconciliationDO visible = requireVisible(request.getId());
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginUpdate(request, operatorUserId);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        reconciliationPolicy.requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReconciliationDO reconciliation = requireLocked(request.getId());
        reconciliationPolicy.requireSameContext(visible, reconciliation, order);
        reconciliationPolicy.requireDraft(reconciliation);
        reconciliationPolicy.requireDraftableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        reconciliationPolicy.validateLossInputs(request.getLosses(), indexItems(orderItems));
        List<ProjectOutsourcingReconciliationChargeDO> oldCharges =
                chargeMapper.selectListByReconciliationIdForUpdate(reconciliation.getId());
        List<ProjectOutsourcingReconciliationLossDO> oldLosses =
                lossMapper.selectListByReconciliationIdForUpdate(reconciliation.getId());
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots =
                cancelSnapshotMapper.selectListByReconciliationIdForUpdate(reconciliation.getId());
        if (!snapshots.isEmpty()) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        Map<String, Object> before = snapshotAssembler.snapshot(
                reconciliation, oldLosses, oldCharges, snapshots);
        reconciliation.setRemark(request.getRemark());
        reconciliation.setAdjustmentAmount(request.getAdjustmentAmount());
        requireSingleRow(reconciliationMapper.updateById(reconciliation));
        requireExactRows(chargeMapper.deleteByReconciliationId(reconciliation.getId()), oldCharges.size());
        requireExactRows(lossMapper.deleteByReconciliationId(reconciliation.getId()), oldLosses.size());
        persistDraftChildren(reconciliation.getId(), request.getLosses(),
                request.getAdjustmentAmount(), request.getAdjustmentReason());
        List<ProjectOutsourcingReconciliationLossDO> persistedLosses =
                lossMapper.selectListByReconciliationId(reconciliation.getId());
        List<ProjectOutsourcingReconciliationChargeDO> persistedCharges =
                chargeMapper.selectListByReconciliationId(reconciliation.getId());
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> persistedSnapshots =
                cancelSnapshotMapper.selectListByReconciliationId(reconciliation.getId());
        createLog(reconciliation, "outsourcing_reconciliation_update", "Update outsourcing reconciliation",
                null, operatorUserId, before,
                snapshotAssembler.snapshot(reconciliation, persistedLosses, persistedCharges, persistedSnapshots));
        dedupCoordinator.complete(command, reconciliation.getId(), DRAFT);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReconciliation(Long reconciliationId, ProjectOutsourcingActionDTO action,
                                     Long operatorUserId) {
        String reason = reconciliationPolicy.normalizeAction(reconciliationId, action, operatorUserId);
        ProjectOutsourcingReconciliationDO visible = requireDeleteVisible(reconciliationId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginAction(reconciliationId, action,
                operatorUserId, "DELETE_RECONCILIATION", "DELETED");
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        reconciliationPolicy.requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReconciliationDO reconciliation = requireLocked(reconciliationId);
        reconciliationPolicy.requireSameContext(visible, reconciliation, order);
        reconciliationPolicy.requireDraft(reconciliation);
        List<ProjectOutsourcingReconciliationChargeDO> charges =
                chargeMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationLossDO> losses =
                lossMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots =
                cancelSnapshotMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        if (!snapshots.isEmpty()) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        requireExactRows(chargeMapper.deleteByReconciliationId(reconciliationId), charges.size());
        requireExactRows(lossMapper.deleteByReconciliationId(reconciliationId), losses.size());
        requireSingleRow(reconciliationMapper.softDeleteDraftAndReleaseSlot(reconciliationId, operatorUserId));
        createLog(reconciliation, "outsourcing_reconciliation_delete", "Delete outsourcing reconciliation",
                reason, operatorUserId, snapshotAssembler.snapshot(reconciliation, losses, charges, snapshots),
                Collections.emptyMap());
        dedupCoordinator.complete(command, reconciliationId, "DELETED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReconciliation(Long reconciliationId, ProjectOutsourcingActionDTO action,
                                      Long operatorUserId) {
        String reason = reconciliationPolicy.normalizeAction(reconciliationId, action, operatorUserId);
        ProjectOutsourcingReconciliationDO visible = requireVisible(reconciliationId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginAction(reconciliationId, action,
                operatorUserId, "CONFIRM_RECONCILIATION", CONFIRMED);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        reconciliationPolicy.requireDraft(visible);
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReconciliationDO reconciliation = requireLocked(reconciliationId);
        reconciliationPolicy.requireSameContext(visible, reconciliation, order);
        statePolicy.validateReconciliationTransition(reconciliation.getStatus(), CONFIRMED);
        reconciliationPolicy.requireDraftableOrder(order);

        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        Map<Long, ProjectOutsourcingOrderItemDO> itemById = indexItems(orderItems);
        List<ProjectOutsourcingReconciliationLossDO> losses =
                lossMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationChargeDO> draftCharges =
                chargeMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> draftSnapshots =
                cancelSnapshotMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        if (!draftSnapshots.isEmpty()) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        reconciliationPolicy.validatePersistedLosses(losses, itemById);
        String adjustmentReason = reconciliationPolicy.requireDraftAdjustment(
                reconciliation.getAdjustmentAmount(), draftCharges);

        List<Long> inputIds = itemIds(orderItems, "INPUT");
        List<Long> allIds = itemIds(orderItems, null);
        List<Long> processedIds = settlementItemIds(orderItems, PROCESSED_OUTPUT);
        List<ProjectOutsourcingIssueLotFactDO> issueFacts =
                issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(inputIds);
        Map<Long, BigDecimal> receiptAllocated = virtualAllocationMapper
                .sumConfirmedReceiptAllocatedQuantityBySourceIssueItemIdsForUpdate(issueItemIds(issueFacts));
        Map<Long, BigDecimal> receiptQuantities =
                receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(allIds);
        List<ProjectOutsourcingReceiptServiceFactDO> processedFacts = outputCostAllocationMapper
                .selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(processedIds);

        ProjectOutsourcingReconciliationPostingPlanner.Plan plan = postingPlanner.prepare(
                reconciliation, order, orderItems, losses, issueFacts, receiptAllocated,
                receiptQuantities, processedFacts, adjustmentReason);
        ProjectOutsourcingSettlementCalculator.Summary summary = plan.getSummary();

        requireExactRows(chargeMapper.deleteByReconciliationId(reconciliationId), draftCharges.size());
        persistLossFacts(plan.getLossValuations(), operatorUserId);
        persistCharges(plan.getCharges());
        applyCancellationSnapshots(plan.getCancelSnapshots());
        ledgerCoordinator.postLossStock(action.getRequestId(), reconciliationId, plan.getStockMutations());
        ledgerCoordinator.postOriginalCosts(reconciliation, summary, adjustmentReason);
        projectStatsService.recalculateProjectCost(reconciliation.getProjectId());

        LocalDateTime confirmedAt = LocalDateTime.now();
        requireSingleRow(reconciliationMapper.markConfirmed(reconciliationId,
                summary.getServiceGrossAmount(), summary.getServiceNetAmount(), summary.getServiceTaxAmount(),
                summary.getCompanyLossCost(), summary.getVendorLossDeduction(), summary.getPayableAmount(),
                action.getRequestId(), operatorUserId, confirmedAt));
        transitionOrderToReconciled(order);
        reconciliation.setStatus(CONFIRMED);
        List<ProjectOutsourcingReconciliationLossDO> persistedLosses =
                lossMapper.selectListByReconciliationId(reconciliationId);
        List<ProjectOutsourcingReconciliationChargeDO> persistedCharges =
                chargeMapper.selectListByReconciliationId(reconciliationId);
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> persistedSnapshots =
                cancelSnapshotMapper.selectListByReconciliationId(reconciliationId);
        createLog(reconciliation, "outsourcing_reconciliation_confirm", "Confirm outsourcing reconciliation",
                reason, operatorUserId,
                snapshotAssembler.snapshot(visible, losses, draftCharges, draftSnapshots),
                snapshotAssembler.snapshotWithSummary(
                        reconciliation, summary, persistedLosses, persistedCharges, persistedSnapshots));
        dedupCoordinator.complete(command, reconciliationId, CONFIRMED);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseReconciliation(Long reconciliationId, ProjectOutsourcingActionDTO action,
                                      Long operatorUserId) {
        String reason = reconciliationPolicy.normalizeAction(reconciliationId, action, operatorUserId);
        ProjectOutsourcingReconciliationDO visible = requireVisible(reconciliationId);
        ProjectOutsourcingCommandDedupDO command = dedupCoordinator.beginAction(reconciliationId, action,
                operatorUserId, "REVERSE_RECONCILIATION", REVERSED);
        if (dedupCoordinator.isCompleted(command)) {
            return;
        }
        if (!CONFIRMED.equals(visible.getStatus())) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        ProjectOutsourcingOrderDO order = requireLockedOrder(visible.getOrderId());
        ProjectOutsourcingReconciliationDO reconciliation = requireLocked(reconciliationId);
        reconciliationPolicy.requireSameContext(visible, reconciliation, order);
        statePolicy.validateReconciliationTransition(reconciliation.getStatus(), REVERSED);
        if (!reconciliationMapper.isLatestConfirmedReconciliationForUpdate(order.getId(), reconciliationId)) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        List<ProjectOutsourcingReconciliationLossDO> losses =
                lossMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationChargeDO> charges =
                chargeMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots =
                cancelSnapshotMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingVirtualOutflowAllocationDO> frozenAllocations =
                virtualAllocationMapper.selectListByOutflowForUpdate(BUSINESS_TYPE, reconciliationId);
        ledgerCoordinator.validateFrozenAllocations(losses, frozenAllocations);

        List<ProjectStockMutationDTO> reverseStock = ledgerCoordinator.lockAndBuildReverseStock(
                reconciliation, order, losses, indexItems(orderItems));
        ledgerCoordinator.postReverseStock(action.getRequestId(), reconciliationId, reverseStock);
        List<ProjectOutsourcingReconciliationLedgerCoordinator.LockedCost> originalCosts =
                ledgerCoordinator.lockOriginalCosts(reconciliation, losses, charges);
        ledgerCoordinator.postReverseCosts(reconciliation, originalCosts, reason);
        projectStatsService.recalculateProjectCost(reconciliation.getProjectId());
        restoreCancellationSnapshots(snapshots, orderItems);
        requireSingleRow(reconciliationMapper.markReversed(
                reconciliationId, action.getRequestId(), operatorUserId, LocalDateTime.now(), reason));
        recomputeOrderAfterReverse(order, orderItems);
        reconciliation.setStatus(REVERSED);
        reconciliation.setActiveSlot(null);
        createLog(reconciliation, "outsourcing_reconciliation_reverse", "Reverse outsourcing reconciliation",
                reason, operatorUserId, snapshotAssembler.snapshot(visible, losses, charges, snapshots),
                snapshotAssembler.snapshot(reconciliation, losses, charges, snapshots));
        dedupCoordinator.complete(command, reconciliationId, REVERSED);
    }

    @Override
    public ProjectOutsourcingReconciliationDO getReconciliation(Long id) {
        return reconciliationMapper.selectVisibleById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectOutsourcingReconciliationDetailDTO getReconciliationDetail(Long id) {
        ProjectOutsourcingReconciliationDO reconciliation = reconciliationMapper.selectVisibleById(id);
        if (reconciliation == null) {
            return null;
        }
        ProjectOutsourcingOrderDO order = orderMapper.selectById(reconciliation.getOrderId());
        if (order == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderId(order.getId());
        List<ProjectOutsourcingReconciliationLossDO> losses =
                lossMapper.selectListByReconciliationId(id);
        return ProjectOutsourcingReconciliationDetailDTO.builder()
                .reconciliation(reconciliation)
                .orderType(order.getOrderType())
                .charges(chargeMapper.selectListByReconciliationId(id))
                .losses(losses)
                .cancelSnapshots(cancelSnapshotMapper.selectListByReconciliationId(id))
                .inputQuantityFacts(buildInputQuantityFacts(order.getOrderType(), orderItems, losses))
                .lossAllocations(virtualAllocationMapper.selectListByOutflow(BUSINESS_TYPE, id))
                .stockLedgers(stockLedgerMapper.selectListByBiz(BUSINESS_TYPE, id))
                .costLedgers(costLedgerMapper.selectListBySource(COST_SOURCE_TYPE, id))
                .operationLogs(operationLogMapper.selectListByObjectCodeAndBizId(OBJECT_CODE, id))
                .build();
    }

    @Override
    public List<ProjectOutsourcingReconciliationChargeDO> getReconciliationCharges(Long reconciliationId) {
        return reconciliationMapper.selectVisibleById(reconciliationId) == null
                ? Collections.emptyList() : chargeMapper.selectListByReconciliationId(reconciliationId);
    }

    @Override
    public List<ProjectOutsourcingReconciliationLossDO> getReconciliationLosses(Long reconciliationId) {
        return reconciliationMapper.selectVisibleById(reconciliationId) == null
                ? Collections.emptyList() : lossMapper.selectListByReconciliationId(reconciliationId);
    }

    @Override
    public List<ProjectOutsourcingReconciliationCancelSnapshotDO> getReconciliationCancelSnapshots(Long id) {
        return reconciliationMapper.selectVisibleById(id) == null
                ? Collections.emptyList() : cancelSnapshotMapper.selectListByReconciliationId(id);
    }

    @Override
    public PageResult<ProjectOutsourcingReconciliationDO> getReconciliationPage(
            ProjectOutsourcingReconciliationPageDTO request) {
        return reconciliationMapper.selectPage(request);
    }

    private List<ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact> buildInputQuantityFacts(
            String orderType, List<ProjectOutsourcingOrderItemDO> orderItems,
            List<ProjectOutsourcingReconciliationLossDO> losses) {
        List<Long> inputIds = itemIds(orderItems, "INPUT");
        Map<Long, BigDecimal> issuedByItem = new LinkedHashMap<>();
        for (ProjectOutsourcingIssueItemDO item
                : issueItemMapper.selectConfirmedItemsByOrderItemIds(inputIds)) {
            issuedByItem.merge(item.getOrderItemId(), item.getQuantity(), BigDecimal::add);
        }
        Map<Long, Map<String, BigDecimal>> receiptByItemAndType = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO item
                : receiptItemMapper.selectConfirmedItemsByOrderItemIds(itemIds(orderItems, null))) {
            receiptByItemAndType.computeIfAbsent(item.getOrderItemId(), ignored -> new LinkedHashMap<>())
                    .merge(item.getItemType(), item.getQuantity(), BigDecimal::add);
        }
        Map<Long, Long> repairedOutputByInput = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : orderItems) {
            if ("OUTPUT".equals(item.getItemRole()) && item.getReturnOfItemId() != null) {
                repairedOutputByInput.put(item.getReturnOfItemId(), item.getId());
            }
        }
        Map<Long, BigDecimal> companyLossByItem = new LinkedHashMap<>();
        Map<Long, BigDecimal> vendorLossByItem = new LinkedHashMap<>();
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            Map<Long, BigDecimal> target = "COMPANY".equals(loss.getResponsibility())
                    ? companyLossByItem : vendorLossByItem;
            target.merge(loss.getOrderItemId(), loss.getQuantity(), BigDecimal::add);
        }

        List<ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact> result = new ArrayList<>();
        for (Long inputId : inputIds) {
            Map<String, BigDecimal> inputReceipts = receiptByItemAndType.getOrDefault(
                    inputId, Collections.emptyMap());
            Long repairedOutputId = repairedOutputByInput.get(inputId);
            Map<String, BigDecimal> repairedOutputReceipts = repairedOutputId == null
                    ? Collections.emptyMap()
                    : receiptByItemAndType.getOrDefault(repairedOutputId, Collections.emptyMap());
            result.add(ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact.builder()
                    .orderItemId(inputId)
                    .netIssuedQuantity(issuedByItem.getOrDefault(inputId, ZERO_QUANTITY))
                    .netConsumedQuantity(inputReceipts.getOrDefault("INPUT_CONSUMPTION", ZERO_QUANTITY))
                    .netUnusedReturnQuantity(inputReceipts.getOrDefault("UNUSED_INPUT_RETURN", ZERO_QUANTITY))
                    .netRepairedReturnQuantity("REPAIR".equals(orderType)
                            ? repairedOutputReceipts.getOrDefault("REPAIRED_RETURN", ZERO_QUANTITY)
                            : ZERO_QUANTITY)
                    .companyLossQuantity(companyLossByItem.getOrDefault(inputId, ZERO_QUANTITY))
                    .vendorLossQuantity(vendorLossByItem.getOrDefault(inputId, ZERO_QUANTITY))
                    .build());
        }
        return result;
    }

    private void persistLossFacts(
            List<ProjectOutsourcingReconciliationPostingPlanner.LossValuation> prepared,
            Long operatorUserId) {
        for (ProjectOutsourcingReconciliationPostingPlanner.LossValuation value : prepared) {
            requireSingleRow(lossMapper.updateValuation(
                    value.getLoss().getId(), value.getUnitCost(), value.getAmount(), operatorUserId));
            value.getLoss().setUnitCost(value.getUnitCost());
            value.getLoss().setAmount(value.getAmount());
            for (ProjectOutsourcingAllocationService.VirtualOutflowAllocation allocation : value.getAllocations()) {
                ProjectOutsourcingVirtualOutflowAllocationDO row =
                        ProjectOutsourcingVirtualOutflowAllocationDO.builder().outflowType(BUSINESS_TYPE)
                                .outflowId(value.getLoss().getReconciliationId())
                                .outflowItemId(value.getLoss().getId())
                                .sourceIssueItemId(allocation.getSourceIssueItemId())
                                .sourceStockLedgerId(allocation.getSourceStockLedgerId())
                                .quantity(allocation.getQuantity()).unitCost(allocation.getUnitCost())
                                .amount(allocation.getAmount()).build();
                row.setTenantId(TenantContextHolder.getRequiredTenantId());
                requireSingleRow(virtualAllocationMapper.insert(row));
                requireGeneratedId(row.getId());
            }
        }
    }

    private void persistCharges(List<ProjectOutsourcingReconciliationChargeDO> charges) {
        for (ProjectOutsourcingReconciliationChargeDO charge : charges) {
            charge.setTenantId(TenantContextHolder.getRequiredTenantId());
            requireSingleRow(chargeMapper.insert(charge));
            requireGeneratedId(charge.getId());
        }
    }

    private void applyCancellationSnapshots(List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots) {
        for (ProjectOutsourcingReconciliationCancelSnapshotDO snapshot : snapshots) {
            snapshot.setTenantId(TenantContextHolder.getRequiredTenantId());
            requireSingleRow(cancelSnapshotMapper.insert(snapshot));
            requireGeneratedId(snapshot.getId());
            requireSingleRow(orderItemMapper.applyCancelledQuantity(snapshot.getOrderItemId(),
                    snapshot.getCancelledQuantityBefore(), snapshot.getCancelledQuantityDelta()));
        }
    }

    private void restoreCancellationSnapshots(List<ProjectOutsourcingReconciliationCancelSnapshotDO> snapshots,
            List<ProjectOutsourcingOrderItemDO> orderItems) {
        Map<Long, ProjectOutsourcingOrderItemDO> itemById = indexItems(orderItems);
        for (ProjectOutsourcingReconciliationCancelSnapshotDO snapshot : snapshots) {
            BigDecimal expected = snapshot.getCancelledQuantityBefore().add(snapshot.getCancelledQuantityDelta());
            requireSingleRow(orderItemMapper.restoreCancelledQuantity(
                    snapshot.getOrderItemId(), expected, snapshot.getCancelledQuantityBefore()));
            ProjectOutsourcingOrderItemDO item = itemById.get(snapshot.getOrderItemId());
            if (item == null) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
            item.setCancelledQuantity(snapshot.getCancelledQuantityBefore());
        }
    }

    private void recomputeOrderAfterReverse(ProjectOutsourcingOrderDO order,
                                            List<ProjectOutsourcingOrderItemDO> orderItems) {
        List<Long> outputIds = itemIds(orderItems, "OUTPUT");
        Map<Long, BigDecimal> receipts = receiptItemMapper
                .sumConfirmedNetQuantityByOrderItemIdsForUpdate(outputIds);
        boolean hasReceipt = receipts.values().stream().anyMatch(value -> value != null && value.signum() > 0);
        String target;
        if (hasReceipt) {
            boolean complete = true;
            for (ProjectOutsourcingOrderItemDO item : orderItems) {
                if (!"OUTPUT".equals(item.getItemRole())) {
                    continue;
                }
                BigDecimal cancelled = item.getCancelledQuantity() == null
                        ? BigDecimal.ZERO : item.getCancelledQuantity();
                BigDecimal required = item.getPlannedQuantity().subtract(cancelled);
                BigDecimal received = receipts.getOrDefault(item.getId(), BigDecimal.ZERO);
                complete &= received.compareTo(required) >= 0;
            }
            target = complete ? PENDING_RECONCILIATION : PARTIALLY_RECEIVED;
        } else {
            List<ProjectOutsourcingIssueLotFactDO> issues = issueItemMapper
                    .selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(itemIds(orderItems, "INPUT"));
            boolean hasIssue = issues.stream().anyMatch(value -> value.getIssuedQuantity() != null
                    && value.getIssuedQuantity().signum() > 0);
            target = hasIssue ? IN_PROGRESS : RELEASED;
        }
        statePolicy.validateOrderTransition(RECONCILED, target);
        requireSingleRow(orderMapper.updateStatus(order.getId(), RECONCILED, target));
    }

    private void transitionOrderToReconciled(ProjectOutsourcingOrderDO order) {
        String current = order.getStatus();
        if (!PENDING_RECONCILIATION.equals(current)) {
            statePolicy.validateOrderTransition(current, PENDING_RECONCILIATION);
            requireSingleRow(orderMapper.updateStatus(order.getId(), current, PENDING_RECONCILIATION));
        }
        statePolicy.validateOrderTransition(PENDING_RECONCILIATION, RECONCILED);
        requireSingleRow(orderMapper.updateStatus(order.getId(), PENDING_RECONCILIATION, RECONCILED));
    }

    private void persistDraftChildren(Long id, List<ProjectOutsourcingReconciliationLossDTO> losses,
                                      BigDecimal adjustmentAmount, String adjustmentReason) {
        for (ProjectOutsourcingReconciliationLossDTO request : losses) {
            ProjectOutsourcingReconciliationLossDO loss = ProjectOutsourcingReconciliationLossDO.builder()
                    .reconciliationId(id).orderItemId(request.getOrderItemId()).quantity(request.getQuantity())
                    .responsibility(request.getResponsibility()).reason(request.getReason())
                    .unitCost(ZERO_MONEY).amount(ZERO_MONEY).build();
            loss.setTenantId(TenantContextHolder.getRequiredTenantId());
            requireSingleRow(lossMapper.insert(loss));
            requireGeneratedId(loss.getId());
        }
        if (adjustmentAmount.signum() != 0) {
            ProjectOutsourcingReconciliationChargeDO adjustment =
                    ProjectOutsourcingReconciliationChargeDO.builder().reconciliationId(id)
                            .chargeType(OTHER_ADJUSTMENT).grossAmount(adjustmentAmount).netAmount(adjustmentAmount)
                            .taxAmount(ZERO_MONEY).remark(adjustmentReason).build();
            adjustment.setTenantId(TenantContextHolder.getRequiredTenantId());
            requireSingleRow(chargeMapper.insert(adjustment));
            requireGeneratedId(adjustment.getId());
        }
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> indexItems(List<ProjectOutsourcingOrderItemDO> items) {
        Map<Long, ProjectOutsourcingOrderItemDO> values = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (values.put(item.getId(), item) != null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
        return values;
    }

    private List<Long> itemIds(List<ProjectOutsourcingOrderItemDO> items, String role) {
        List<Long> ids = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (role == null || role.equals(item.getItemRole())) {
                ids.add(item.getId());
            }
        }
        return ids;
    }

    private List<Long> settlementItemIds(List<ProjectOutsourcingOrderItemDO> items, String basis) {
        List<Long> ids = new ArrayList<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (basis.equals(item.getSettlementBasis())) {
                ids.add(item.getId());
            }
        }
        return ids;
    }

    private List<Long> issueItemIds(List<ProjectOutsourcingIssueLotFactDO> facts) {
        Set<Long> ids = new TreeSet<>();
        for (ProjectOutsourcingIssueLotFactDO fact : facts) {
            ids.add(fact.getIssueItemId());
        }
        return new ArrayList<>(ids);
    }

    private ProjectOutsourcingReconciliationDO requireVisible(Long id) {
        ProjectOutsourcingReconciliationDO value = reconciliationMapper.selectVisibleById(id);
        if (value == null) {
            throw exception(OUTSOURCING_RECONCILIATION_NOT_EXISTS);
        }
        return value;
    }

    private ProjectOutsourcingReconciliationDO requireDeleteVisible(Long id) {
        ProjectOutsourcingReconciliationDO value = reconciliationMapper.selectVisibleById(id);
        if (value == null) {
            value = reconciliationMapper.selectVisibleByIdIncludingDeleted(id);
        }
        if (value == null) {
            throw exception(OUTSOURCING_RECONCILIATION_NOT_EXISTS);
        }
        return value;
    }

    private ProjectOutsourcingReconciliationDO requireLocked(Long id) {
        ProjectOutsourcingReconciliationDO value = reconciliationMapper.selectByIdForUpdate(id);
        if (value == null) {
            throw exception(OUTSOURCING_RECONCILIATION_NOT_EXISTS);
        }
        return value;
    }

    private ProjectOutsourcingOrderDO requireLockedOrder(Long id) {
        ProjectOutsourcingOrderDO value = orderMapper.selectByIdForUpdate(id);
        if (value == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        return value;
    }

    private ProjectOutsourcingOrderDO requireVisibleOrder(Long id) {
        ProjectOutsourcingOrderDO value = orderMapper.selectById(id);
        if (value == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        return value;
    }

    private void requireSingleRow(int rows) {
        requireExactRows(rows, 1);
    }

    private void requireExactRows(int rows, int expected) {
        if (rows != expected) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private void requireGeneratedId(Long id) {
        if (id == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private BigDecimal nonNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private ServiceException mapReconciliationDuplicate(DuplicateKeyException duplicate) {
        String message = exceptionMessage(duplicate).toLowerCase(Locale.ROOT);
        return message.contains("uk_outsourcing_reconciliation_no")
                ? exception(OUTSOURCING_RECONCILIATION_NO_DUPLICATE)
                : exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
    }

    private String exceptionMessage(Throwable throwable) {
        StringBuilder message = new StringBuilder();
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current.getMessage() != null) {
                message.append(' ').append(current.getMessage());
            }
        }
        return message.toString();
    }

    private void createLog(ProjectOutsourcingReconciliationDO value, String actionType, String actionName,
            String reason, Long operator, Map<String, Object> before, Map<String, Object> after) {
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(value.getId()).projectId(value.getProjectId())
                .actionType(actionType).actionName(actionName).reason(reason).operatorUserId(operator)
                .beforeSnapshot(before).afterSnapshot(after).remark(reason).build());
    }

}
