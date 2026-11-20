package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostResultDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;

@Component
public class ProjectOutsourcingReconciliationLedgerCoordinator {

    private static final String BUSINESS_TYPE = "OUTSOURCING_RECONCILIATION";
    private static final String COST_SOURCE = "outsourcing_reconciliation";
    private static final String COST_REVERSE_SOURCE = "outsourcing_reconciliation_reverse";
    private static final String COST_SERVICE = "outsourcing_service";
    private static final String COST_LOSS = "outsourcing_loss";
    private static final String COST_ADJUSTMENT = "outsourcing_adjustment";

    @javax.annotation.Resource
    private ProjectBaseMapper projectBaseMapper;

    private final ProjectStockBatchPostingService stockPostingService;
    private final ProjectStockLedgerMapper stockLedgerMapper;
    private final ProjectCostLedgerPostingService costPostingService;
    private final ProjectCostLedgerMapper costLedgerMapper;
    private final ProjectOutsourcingAllocationService allocationService;

    public ProjectOutsourcingReconciliationLedgerCoordinator(ProjectStockBatchPostingService stockPostingService,
            ProjectStockLedgerMapper stockLedgerMapper, ProjectCostLedgerPostingService costPostingService,
            ProjectCostLedgerMapper costLedgerMapper, ProjectOutsourcingAllocationService allocationService) {
        this.stockPostingService = stockPostingService;
        this.stockLedgerMapper = stockLedgerMapper;
        this.costPostingService = costPostingService;
        this.costLedgerMapper = costLedgerMapper;
        this.allocationService = allocationService;
    }

    public void postLossStock(String requestId, Long reconciliationId, List<ProjectStockMutationDTO> mutations) {
        postStock(requestId, reconciliationId, "POST", mutations);
    }

    public void postOriginalCosts(ProjectOutsourcingReconciliationDO reconciliation,
            ProjectOutsourcingSettlementCalculator.Summary summary, String adjustmentReason) {
        postOriginalCost(reconciliation, COST_SERVICE, summary.getServiceNetAmount(), reconciliation.getRemark());
        postOriginalCost(reconciliation, COST_LOSS, summary.getCompanyLossCost(), reconciliation.getRemark());
        postOriginalCost(reconciliation, COST_ADJUSTMENT, summary.getAdjustmentAmount(), adjustmentReason);
    }

    public void postRepairCosts(ProjectOutsourcingReconciliationDO reconciliation,
            ProjectOutsourcingSettlementCalculator.Summary summary, String adjustmentReason) {
        if (summary.getCompanyLossCost().signum() != 0 || summary.getVendorLossDeduction().signum() != 0) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        if (reconciliation.getFinalPayableAmount() != null) {
            postOriginalCost(reconciliation, COST_SERVICE, summary.getPayableAmount(), reconciliation.getRemark());
            return;
        }
        postOriginalCost(reconciliation, COST_SERVICE, summary.getServiceNetAmount(), reconciliation.getRemark());
        postOriginalCost(reconciliation, COST_ADJUSTMENT, summary.getAdjustmentAmount(), adjustmentReason);
    }

    public List<ProjectStockMutationDTO> lockAndBuildReverseStock(ProjectOutsourcingReconciliationDO reconciliation,
            ProjectOutsourcingOrderDO order, List<ProjectOutsourcingReconciliationLossDO> losses,
            Map<Long, ProjectOutsourcingOrderItemDO> itemById) {
        List<ProjectStockMutationDTO> mutations = new ArrayList<>();
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            ProjectOutsourcingOrderItemDO item = itemById.get(loss.getOrderItemId());
            if (item == null || !"INPUT".equals(item.getItemRole())) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
            String warehouseCode = "outsourcing:" + order.getVendorId();
            ProjectStockLedgerDO source = stockLedgerMapper.selectByIdempotencyKey(
                    lossStockKey(reconciliation.getId(), loss.getId(), false));
            // New single-warehouse reconciliations have no inventory legs.
            if (source == null) {
                continue;
            }
            if (source.getId() == null || !BUSINESS_TYPE.equals(source.getBizType())
                    || !Objects.equals(reconciliation.getId(), source.getBizId())
                    || !Objects.equals(item.getMaterialId(), source.getMaterialId())
                    || !Objects.equals(order.getProjectId(), source.getProjectId())
                    || !Objects.equals(warehouseCode, source.getWarehouseCode())
                    || !"out".equals(source.getDirection())
                    || source.getChangeQty() == null || source.getChangeQty().negate().compareTo(loss.getQuantity()) != 0
                    || source.getUnitPrice() == null || source.getUnitPrice().compareTo(loss.getUnitCost()) != 0
                    || source.getAmount() == null || source.getAmount().compareTo(loss.getAmount()) != 0) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
            // Preserve validation of historical virtual facts, but never add them to physical stock.

        }
        return mutations;
    }

    public List<LockedCost> lockOriginalCosts(ProjectOutsourcingReconciliationDO reconciliation,
            List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingReconciliationChargeDO> charges) {
        // 冲销必须在锁原台账之前取得项目锁，与入账及当前读汇总保持相同顺序。
        if (projectBaseMapper.selectByIdForUpdate(reconciliation.getProjectId()) == null) {
            throw exception(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);
        }
        Map<String, BigDecimal> amounts = deriveCostAmounts(reconciliation, losses, charges);
        if (reconciliation.getFinalPayableAmount() != null) {
            requireSameAmount(reconciliation.getFinalPayableAmount(), reconciliation.getPayableAmount());
            requireSameAmount(BigDecimal.ZERO, amounts.get(COST_ADJUSTMENT));
            amounts.put(COST_SERVICE, reconciliation.getPayableAmount());
        }
        List<ExpectedCost> expected = new ArrayList<>();
        locateOriginalCost(expected, reconciliation, COST_SERVICE, amounts.get(COST_SERVICE));
        locateOriginalCost(expected, reconciliation, COST_LOSS, amounts.get(COST_LOSS));
        locateOriginalCost(expected, reconciliation, COST_ADJUSTMENT, amounts.get(COST_ADJUSTMENT));
        expected.sort(Comparator.comparing(value -> value.located.getId()));
        List<LockedCost> values = new ArrayList<>(expected.size());
        for (ExpectedCost value : expected) {
            ProjectCostLedgerDO source = costLedgerMapper.selectByIdForUpdate(value.located.getId());
            validateOriginalCost(source, reconciliation, value.type, value.amount);
            values.add(new LockedCost(source, value.type, value.amount));
        }
        return values;
    }

    public void postReverseStock(String requestId, Long reconciliationId,
            List<ProjectStockMutationDTO> mutations) {
        postStock(requestId, reconciliationId, "REVERSE", mutations);
    }

    public void postReverseCosts(ProjectOutsourcingReconciliationDO reconciliation,
            List<LockedCost> costs, String reason) {
        for (LockedCost cost : costs) {
            Long id = costPostingService.post(ProjectCostLedgerPostReqDTO.builder()
                    .idempotencyKey(costKey(reconciliation.getId(), cost.type, true))
                    .projectId(reconciliation.getProjectId()).sourceType(COST_REVERSE_SOURCE)
                    .sourceId(reconciliation.getId()).costType(cost.type).amount(cost.amount.negate())
                    .occurDate(LocalDate.now()).remark(reason).reverseSourceId(cost.source.getId()).build());
            requireGeneratedId(id);
        }
    }

    public void validateFrozenAllocations(List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> rows) {
        Map<Long, ProjectOutsourcingReconciliationLossDO> lossById = new LinkedHashMap<>();
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            lossById.put(loss.getId(), loss);
        }
        Map<Long, BigDecimal> quantityByLoss = new LinkedHashMap<>();
        Map<Long, BigDecimal> amountByLoss = new LinkedHashMap<>();
        List<ProjectOutsourcingAllocationService.FrozenOutflowAllocation> frozen = new ArrayList<>();
        for (ProjectOutsourcingVirtualOutflowAllocationDO row : rows) {
            if (!lossById.containsKey(row.getOutflowItemId()) || row.getId() == null
                    || row.getSourceIssueItemId() == null || row.getSourceStockLedgerId() == null
                    || row.getQuantity() == null || row.getQuantity().signum() <= 0
                    || row.getUnitCost() == null || row.getUnitCost().signum() < 0
                    || row.getAmount() == null || row.getAmount().signum() < 0) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
            quantityByLoss.merge(row.getOutflowItemId(), row.getQuantity(), BigDecimal::add);
            amountByLoss.merge(row.getOutflowItemId(), row.getAmount(), BigDecimal::add);
            frozen.add(new ProjectOutsourcingAllocationService.FrozenOutflowAllocation(row.getId(),
                    row.getSourceIssueItemId(), row.getSourceStockLedgerId(), row.getQuantity(),
                    row.getUnitCost(), row.getAmount()));
        }
        allocationService.buildReversalAllocations(frozen);
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            if (quantityByLoss.getOrDefault(loss.getId(), BigDecimal.ZERO).compareTo(loss.getQuantity()) != 0
                    || amountByLoss.getOrDefault(loss.getId(), BigDecimal.ZERO).compareTo(loss.getAmount()) != 0) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
        }
    }

    private void postOriginalCost(ProjectOutsourcingReconciliationDO reconciliation, String type,
            BigDecimal amount, String remark) {
        if (amount.signum() == 0) {
            return;
        }
        Long id = costPostingService.post(ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey(costKey(reconciliation.getId(), type, false))
                .projectId(reconciliation.getProjectId()).sourceType(COST_SOURCE)
                .sourceId(reconciliation.getId()).costType(type).amount(amount)
                .occurDate(LocalDate.now()).remark(remark).build());
        requireGeneratedId(id);
    }

    private void locateOriginalCost(List<ExpectedCost> values, ProjectOutsourcingReconciliationDO reconciliation,
            String type, BigDecimal amount) {
        if (amount.signum() == 0) {
            return;
        }
        ProjectCostLedgerDO located = costLedgerMapper.selectByIdempotencyKey(
                costKey(reconciliation.getId(), type, false));
        if (located == null || located.getId() == null) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
        values.add(new ExpectedCost(located, type, amount));
    }

    private void validateOriginalCost(ProjectCostLedgerDO source,
            ProjectOutsourcingReconciliationDO reconciliation, String type, BigDecimal amount) {
        if (source == null || !COST_SOURCE.equals(source.getSourceType())
                || !Objects.equals(reconciliation.getId(), source.getSourceId())
                || !Objects.equals(reconciliation.getProjectId(), source.getProjectId())
                || !type.equals(source.getCostType()) || source.getAmount() == null
                || source.getAmount().compareTo(amount) != 0 || Boolean.TRUE.equals(source.getReverseFlag())) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
    }

    private Map<String, BigDecimal> deriveCostAmounts(ProjectOutsourcingReconciliationDO reconciliation,
            List<ProjectOutsourcingReconciliationLossDO> losses,
            List<ProjectOutsourcingReconciliationChargeDO> charges) {
        // 冲销必须在锁原台账之前取得项目锁，与入账及当前读汇总保持相同顺序。
        if (projectBaseMapper.selectByIdForUpdate(reconciliation.getProjectId()) == null) {
            throw exception(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);
        }
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        amounts.put(COST_SERVICE, BigDecimal.ZERO);
        amounts.put(COST_LOSS, BigDecimal.ZERO);
        amounts.put(COST_ADJUSTMENT, BigDecimal.ZERO);
        for (ProjectOutsourcingReconciliationChargeDO charge : charges) {
            if (charge == null || !Objects.equals(reconciliation.getId(), charge.getReconciliationId())) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
            if ("SERVICE_FEE".equals(charge.getChargeType())) {
                addAmount(amounts, COST_SERVICE, charge.getNetAmount());
            } else if ("OTHER_ADJUSTMENT".equals(charge.getChargeType())) {
                addAmount(amounts, COST_ADJUSTMENT, charge.getNetAmount());
            } else if (!"LOSS_DEDUCTION".equals(charge.getChargeType())) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
        }
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            if (loss == null || !Objects.equals(reconciliation.getId(), loss.getReconciliationId())
                    || loss.getAmount() == null) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
            if ("COMPANY".equals(loss.getResponsibility())) {
                addAmount(amounts, COST_LOSS, loss.getAmount());
            } else if (!"VENDOR".equals(loss.getResponsibility())) {
                throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
            }
        }
        requireSameAmount(reconciliation.getServiceNetAmount(), amounts.get(COST_SERVICE));
        requireSameAmount(reconciliation.getCompanyLossCost(), amounts.get(COST_LOSS));
        requireSameAmount(reconciliation.getAdjustmentAmount(), amounts.get(COST_ADJUSTMENT));
        return amounts;
    }

    private void addAmount(Map<String, BigDecimal> amounts, String type, BigDecimal amount) {
        if (amount == null) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
        amounts.put(type, amounts.get(type).add(amount));
    }

    private void requireSameAmount(BigDecimal header, BigDecimal detail) {
        if (header == null || detail == null || header.compareTo(detail) != 0) {
            throw exception(OUTSOURCING_REVERSAL_ORDER_INVALID);
        }
    }

    private void postStock(String requestId, Long reconciliationId, String action,
            List<ProjectStockMutationDTO> mutations) {
        if (mutations.isEmpty()) {
            return;
        }
        ProjectStockBatchPostResultDTO result = stockPostingService.postBatch(ProjectStockBatchPostReqDTO.builder()
                .requestId(requestId).action(action).bizType(BUSINESS_TYPE).bizId(reconciliationId)
                .mutations(mutations).build());
        if (result == null || !Objects.equals(requestId, result.getRequestId())
                || result.getLedgerIdByIdempotencyKey() == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        for (ProjectStockMutationDTO mutation : mutations) {
            if (result.getLedgerIdByIdempotencyKey().get(mutation.getIdempotencyKey()) == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
        }
    }

    private String lossStockKey(Long reconciliationId, Long lossId, boolean reverse) {
        return "OSRC:" + reconciliationId + ":" + lossId + ":LOSS:" + (reverse ? "R" : "P");
    }

    private String costKey(Long reconciliationId, String type, boolean reverse) {
        return "OSRC-COST:" + reconciliationId + ":" + type + ":" + (reverse ? "R" : "P");
    }

    private void requireGeneratedId(Long id) {
        if (id == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    @AllArgsConstructor
    public static final class LockedCost {
        private final ProjectCostLedgerDO source;
        private final String type;
        private final BigDecimal amount;
    }

    @AllArgsConstructor
    private static final class ExpectedCost {
        private final ProjectCostLedgerDO located;
        private final String type;
        private final BigDecimal amount;
    }

}
