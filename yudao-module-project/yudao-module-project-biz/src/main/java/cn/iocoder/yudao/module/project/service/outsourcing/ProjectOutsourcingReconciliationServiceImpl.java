package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingVirtualFlowPolicy;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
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
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationChargeMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationLossMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationReceiptSnapshotDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
@Slf4j
public class ProjectOutsourcingReconciliationServiceImpl implements ProjectOutsourcingReconciliationService {

    private static final String OBJECT_CODE = "project_outsourcing_reconciliation";
    private static final String BUSINESS_TYPE = "OUTSOURCING_RECONCILIATION";
    private static final String COST_SOURCE_TYPE = "outsourcing_reconciliation";
    private static final String DRAFT = "DRAFT";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String REVERSED = "REVERSED";
    private static final String PENDING_RECONCILIATION = "PENDING_RECONCILIATION";
    private static final String RECONCILED = "RECONCILED";
    private static final String OTHER_ADJUSTMENT = "OTHER_ADJUSTMENT";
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

    @Resource private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Resource private ProjectStockLedgerMapper stockLedgerMapper;
    @Resource private ProjectCostLedgerMapper costLedgerMapper;
    @Resource private ProjectOperationLogMapper operationLogMapper;
    @Resource private ProjectOutsourcingReconciliationDedupCoordinator dedupCoordinator;
    @Resource private ProjectOutsourcingRepairSettlementPlanner repairSettlementPlanner;
    @Resource private ProjectOutsourcingRepairQuantityService repairQuantityService;
    @Resource private ProjectOutsourcingReconciliationLedgerCoordinator ledgerCoordinator;
    @Resource private ProjectStatsService projectStatsService;
    @Resource private ProjectOutsourcingReconciliationPolicy reconciliationPolicy;
    @Resource private ProjectOutsourcingReconciliationSnapshotAssembler snapshotAssembler;
    @Resource private ProjectOutsourcingReconciliationReceiptSnapshotService receiptSnapshotService;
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
        reconciliationPolicy.requireFinalPayableAmount(request.getFinalPayableAmount());
        if (reconciliationMapper.selectByReconciliationNo(request.getReconciliationNo()) != null) {
            throw exception(OUTSOURCING_RECONCILIATION_NO_DUPLICATE);
        }
        ProjectOutsourcingOrderDO order = requireLockedOrder(request.getOrderId());
        reconciliationPolicy.requireDraftableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        requireNoLosses(request.getLosses());
        BigDecimal finalTaxRate = reconciliationPolicy.resolveFinalTaxRate(null, request.getFinalTaxRate());
        ProjectOutsourcingReconciliationDO reconciliation = ProjectOutsourcingReconciliationDO.builder()
                .reconciliationNo(request.getReconciliationNo()).orderId(order.getId())
                .projectId(order.getProjectId()).status(DRAFT).activeSlot(1)
                .serviceGrossAmount(ZERO_MONEY).serviceNetAmount(ZERO_MONEY).serviceTaxAmount(ZERO_MONEY)
                .companyLossCost(ZERO_MONEY).vendorLossDeduction(ZERO_MONEY)
                .adjustmentAmount(request.getAdjustmentAmount()).payableAmount(ZERO_MONEY)
                .finalPayableAmount(request.getFinalPayableAmount()).finalTaxRate(finalTaxRate)
                .finalNetPayableAmount(ProjectTaxMoney.net(request.getFinalPayableAmount(), finalTaxRate))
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
        createLog(reconciliation, "outsourcing_reconciliation_create", "创建外协对账",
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
        reconciliationPolicy.requireSameAmountMode(reconciliation, request.getFinalPayableAmount());
        BigDecimal finalTaxRate = reconciliationPolicy.resolveFinalTaxRate(reconciliation, request.getFinalTaxRate());
        reconciliationPolicy.requireDraftableOrder(order);
        List<ProjectOutsourcingOrderItemDO> orderItems = orderItemMapper.selectListByOrderIdForUpdate(order.getId());
        requireNoLosses(request.getLosses());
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
        reconciliation.setFinalPayableAmount(request.getFinalPayableAmount());
        reconciliation.setFinalTaxRate(finalTaxRate);
        if (request.getFinalPayableAmount() != null) {
            reconciliation.setFinalNetPayableAmount(ProjectTaxMoney.net(request.getFinalPayableAmount(), finalTaxRate));
        }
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
        createLog(reconciliation, "outsourcing_reconciliation_update", "修改外协对账",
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
        createLog(reconciliation, "outsourcing_reconciliation_delete", "删除外协对账",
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
        List<ProjectOutsourcingReconciliationLossDO> losses =
                lossMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationChargeDO> draftCharges =
                chargeMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> draftSnapshots =
                cancelSnapshotMapper.selectListByReconciliationIdForUpdate(reconciliationId);
        if (!draftSnapshots.isEmpty()) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        requireNoLosses(losses);
        String adjustmentReason = reconciliationPolicy.requireDraftAdjustment(
                reconciliation.getAdjustmentAmount(), draftCharges);

        List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> receiptSnapshots =
                reconciliation.getFinalPayableAmount() == null ? null
                        : receiptSnapshotService.freeze(reconciliation.getProjectId(), order.getId());
        Map<Long, BigDecimal> receiptQuantities = new LinkedHashMap<>();
        if (receiptSnapshots == null) {
            receiptQuantities = receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(itemIds(orderItems, null));
        } else {
            for (ProjectOutsourcingReconciliationReceiptSnapshotDTO receipt : receiptSnapshots) {
                for (ProjectOutsourcingReconciliationReceiptSnapshotDTO.Item item : receipt.getItems()) {
                    receiptQuantities.merge(item.getOrderItemId(), item.getQuantity(), BigDecimal::add);
                }
            }
        }
        ProjectOutsourcingRepairSettlementPlanner.Plan plan = repairSettlementPlanner.prepare(
                reconciliation, orderItems, repairQuantityService.issued(orderItems), receiptQuantities, adjustmentReason);
        ProjectOutsourcingSettlementCalculator.Summary summary = plan.getSummary();

        requireExactRows(chargeMapper.deleteByReconciliationId(reconciliationId), draftCharges.size());

        persistCharges(plan.getCharges());
        applyCancellationSnapshots(plan.getCancelSnapshots());

        ledgerCoordinator.postRepairCosts(reconciliation, summary, adjustmentReason);
        projectStatsService.recalculateProjectCost(reconciliation.getProjectId());

        LocalDateTime confirmedAt = LocalDateTime.now();
        int confirmedRows = receiptSnapshots == null
                ? reconciliationMapper.markConfirmed(reconciliationId,
                        summary.getServiceGrossAmount(), summary.getServiceNetAmount(), summary.getServiceTaxAmount(),
                        summary.getCompanyLossCost(), summary.getVendorLossDeduction(), summary.getPayableAmount(),
                        action.getRequestId(), operatorUserId, confirmedAt)
                : reconciliationMapper.markConfirmedWithReceiptSnapshot(reconciliationId,
                        summary.getServiceGrossAmount(), summary.getServiceNetAmount(), summary.getServiceTaxAmount(),
                        summary.getCompanyLossCost(), summary.getVendorLossDeduction(), summary.getPayableAmount(),
                        action.getRequestId(), operatorUserId, confirmedAt, JsonUtils.toJsonString(receiptSnapshots));
        requireSingleRow(confirmedRows);
        transitionOrderToReconciled(order);
        reconciliation.setStatus(CONFIRMED);
        List<ProjectOutsourcingReconciliationLossDO> persistedLosses =
                lossMapper.selectListByReconciliationId(reconciliationId);
        List<ProjectOutsourcingReconciliationChargeDO> persistedCharges =
                chargeMapper.selectListByReconciliationId(reconciliationId);
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> persistedSnapshots =
                cancelSnapshotMapper.selectListByReconciliationId(reconciliationId);
        createLog(reconciliation, "outsourcing_reconciliation_confirm", "确认外协对账",
                reason, operatorUserId,
                snapshotAssembler.snapshot(visible, losses, draftCharges, draftSnapshots),
                snapshotAssembler.snapshotWithSummary(
                        reconciliation, summary, persistedLosses, persistedCharges, persistedSnapshots));
        dedupCoordinator.completeSettlement(command, reconciliation, CONFIRMED);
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
        requireNoLosses(losses);
        List<ProjectOutsourcingReconciliationLedgerCoordinator.LockedCost> originalCosts =
                ledgerCoordinator.lockOriginalCosts(reconciliation, losses, charges);
        ledgerCoordinator.postReverseCosts(reconciliation, originalCosts, reason);
        projectStatsService.recalculateProjectCost(reconciliation.getProjectId());
        restoreCancellationSnapshots(snapshots, orderItems);
        requireSingleRow(reconciliationMapper.markReversed(
                reconciliationId, action.getRequestId(), operatorUserId, LocalDateTime.now(), reason));
        repairQuantityService.refreshOrderStatus(order, orderItems);
        reconciliation.setStatus(REVERSED);
        reconciliation.setActiveSlot(null);
        createLog(reconciliation, "outsourcing_reconciliation_reverse", "冲销外协对账",
                reason, operatorUserId, snapshotAssembler.snapshot(visible, losses, charges, snapshots),
                snapshotAssembler.snapshot(reconciliation, losses, charges, snapshots));
        dedupCoordinator.completeSettlement(command, reconciliation, REVERSED);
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
        List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> receiptSnapshots = readReceiptSnapshots(reconciliation);
        // 原费用与反向费用均限定本单来源 ID，沿用租户和项目数据权限。
        List<ProjectCostLedgerDO> costLedgers = new ArrayList<>(
                costLedgerMapper.selectListBySource(COST_SOURCE_TYPE, id));
        costLedgers.addAll(costLedgerMapper.selectListBySource("outsourcing_reconciliation_reverse", id));
        return ProjectOutsourcingReconciliationDetailDTO.builder()
                .reconciliation(reconciliation)
                .orderType(order.getOrderType())
                .charges(chargeMapper.selectListByReconciliationId(id))
                .losses(losses)
                .cancelSnapshots(cancelSnapshotMapper.selectListByReconciliationId(id))
                .receiptSnapshots(receiptSnapshots)
                .inputQuantityFacts(buildInputQuantityFacts(order.getOrderType(), orderItems, losses, receiptSnapshots))
                .lossAllocations(virtualAllocationMapper.selectListByOutflow(BUSINESS_TYPE, id))
                .stockLedgers(stockLedgerMapper.selectListByBiz(BUSINESS_TYPE, id))
                .costLedgers(costLedgers)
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
            List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> receiptSnapshots) {
        List<Long> inputIds = itemIds(orderItems, "INPUT");
        Map<Long, BigDecimal> issuedByItem = new LinkedHashMap<>();
        Map<Long, Map<String, BigDecimal>> receiptByItemAndType = new LinkedHashMap<>();
        if (receiptSnapshots == null) {
            for (ProjectOutsourcingIssueItemDO item : issueItemMapper.selectConfirmedItemsByOrderItemIds(inputIds)) {
                issuedByItem.merge(item.getOrderItemId(), item.getQuantity(), BigDecimal::add);
            }
            for (ProjectOutsourcingReceiptItemDO item
                    : receiptItemMapper.selectConfirmedItemsByOrderItemIds(itemIds(orderItems, null))) {
                receiptByItemAndType.computeIfAbsent(item.getOrderItemId(), ignored -> new LinkedHashMap<>())
                        .merge(item.getItemType(), item.getQuantity(), BigDecimal::add);
            }
        } else {
            for (ProjectOutsourcingReconciliationReceiptSnapshotDTO receipt : receiptSnapshots) {
                for (ProjectOutsourcingReconciliationReceiptSnapshotDTO.Item item : receipt.getItems()) {
                    receiptByItemAndType.computeIfAbsent(item.getOrderItemId(), ignored -> new LinkedHashMap<>())
                            .merge(item.getItemType(), item.getQuantity(), BigDecimal::add);
                }
            }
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
            BigDecimal unrepaired = inputReceipts.getOrDefault("UNUSED_INPUT_RETURN", ZERO_QUANTITY);
            BigDecimal repaired = "REPAIR".equals(orderType)
                    ? repairedOutputReceipts.getOrDefault("REPAIRED_RETURN", ZERO_QUANTITY) : ZERO_QUANTITY;
            result.add(ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact.builder()
                    .orderItemId(inputId)
                    // 确认时发出量已逐行核对等于全部返回量，冲销后仍展示该历史数量。
                    .netIssuedQuantity(receiptSnapshots == null ? issuedByItem.getOrDefault(inputId, ZERO_QUANTITY)
                            : repaired.add(unrepaired))
                    .netConsumedQuantity(inputReceipts.getOrDefault("INPUT_CONSUMPTION", ZERO_QUANTITY))
                    .netUnusedReturnQuantity(unrepaired)
                    .netRepairedReturnQuantity(repaired)
                    .companyLossQuantity(companyLossByItem.getOrDefault(inputId, ZERO_QUANTITY))
                    .vendorLossQuantity(vendorLossByItem.getOrDefault(inputId, ZERO_QUANTITY))
                    .build());
        }
        return result;
    }

    private List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> readReceiptSnapshots(
            ProjectOutsourcingReconciliationDO reconciliation) {
        if (reconciliation.getFinalPayableAmount() == null || DRAFT.equals(reconciliation.getStatus())) {
            return null;
        }
        String json = reconciliation.getReceiptSnapshotJson();
        List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> snapshots = json == null ? null
                : JsonUtils.parseObjectQuietly(json,
                        new TypeReference<List<ProjectOutsourcingReconciliationReceiptSnapshotDTO>>() { });
        if (snapshots == null) {
            log.error("外协对账详情读取失败：对账单{}缺失或无法解析已确认收货快照", reconciliation.getId());
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        return snapshots;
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

    private void transitionOrderToReconciled(ProjectOutsourcingOrderDO order) {
        String current = order.getStatus();
        if (!PENDING_RECONCILIATION.equals(current)) {
            statePolicy.validateOrderTransition(current, PENDING_RECONCILIATION);
            requireSingleRow(orderMapper.updateStatus(order.getId(), current, PENDING_RECONCILIATION));
        }
        statePolicy.validateOrderTransition(PENDING_RECONCILIATION, RECONCILED);
        requireSingleRow(orderMapper.updateStatus(order.getId(), PENDING_RECONCILIATION, RECONCILED));
    }

    private void requireNoLosses(List<?> losses) {
        if (losses != null && !losses.isEmpty()) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "外协维修对账失败：不允许登记损耗，未修好产品请登记返回" );
        }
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
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(value);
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
