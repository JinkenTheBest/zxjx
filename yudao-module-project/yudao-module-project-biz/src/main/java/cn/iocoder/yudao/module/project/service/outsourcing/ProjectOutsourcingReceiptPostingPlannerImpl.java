package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptServiceFactDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOutputCostAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper.ConfirmedAllocationTotals;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import org.springframework.stereotype.Component;
import cn.iocoder.yudao.framework.common.exception.ServiceException;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;

/**
 * Deterministic receipt posting planner. Database writes remain in the aggregate service.
 */
@Component
public class ProjectOutsourcingReceiptPostingPlannerImpl implements ProjectOutsourcingReceiptPostingPlanner {

    private static final String OUTFLOW_TYPE = "OUTSOURCING_RECEIPT";

    @Resource private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Resource private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Resource private ProjectOutsourcingOutputCostAllocationMapper outputCostAllocationMapper;
    @Resource private ProjectOutsourcingAllocationService allocationService;
    @Resource private ProjectOutsourcingReceiptCostPolicy receiptCostPolicy;
    @Resource private ProjectOutsourcingReceiptFifoMappingResolver fifoMappingResolver;

    @Override
    public PreparedPosting prepare(ProjectOutsourcingOrderDO order,
            List<ProjectOutsourcingReceiptItemDO> receiptItems,
            List<ProjectOutsourcingOrderItemDO> orderItems,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings) {
        if (order == null || order.getId() == null || order.getProjectId() == null
                || receiptItems == null || receiptItems.isEmpty() || orderItems == null || mappings == null) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        List<ProjectOutsourcingReceiptItemDO> orderedItems = new ArrayList<>(receiptItems);
        validateAndSortReceiptItems(orderedItems);
        Map<Long, ProjectOutsourcingOrderItemDO> orderItemById = indexOrderItems(orderItems, order.getId());
        Map<Long, ProjectOutsourcingReceiptItemDO> receiptItemById = indexReceiptItems(orderedItems);
        Long receiptId = orderedItems.get(0).getReceiptId();

        List<Long> virtualOrderItemIds = distinctVirtualOrderItemIds(orderedItems, orderItemById);
        List<ProjectOutsourcingIssueLotFactDO> lotFacts =
                issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(virtualOrderItemIds);
        List<Long> issueItemIds = distinctIssueItemIds(lotFacts);
        Map<Long, ConfirmedAllocationTotals> allocatedByIssueItem = new LinkedHashMap<>(virtualAllocationMapper
                .sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(issueItemIds));

        List<ProjectOutsourcingVirtualOutflowAllocationDO> virtualAllocations = new ArrayList<>();
        List<Long> allocationItemIds = new ArrayList<>();
        for (ProjectOutsourcingReceiptItemDO item : orderedItems) {
            if (!isVirtualOutflow(item.getItemType())) {
                continue;
            }
            Long sourceOrderItemId = virtualSourceOrderItemId(item, orderItemById);
            List<ProjectOutsourcingAllocationService.IssueLot> candidates = new ArrayList<>();
            for (ProjectOutsourcingIssueLotFactDO fact : lotFacts) {
                if (Objects.equals(sourceOrderItemId, fact.getOrderItemId())
                        && Objects.equals(item.getMaterialId(), fact.getMaterialId())) {
                    ConfirmedAllocationTotals allocated = allocatedByIssueItem.getOrDefault(
                            fact.getIssueItemId(), new ConfirmedAllocationTotals(zeroQuantity(), zeroMoney()));
                    candidates.add(new ProjectOutsourcingAllocationService.IssueLot(
                            fact.getIssueItemId(), fact.getTargetStockLedgerId(), fact.getConfirmedAt(),
                            fact.getIssuedQuantity(), allocated.getQuantity(), allocated.getAmount(),
                            fact.getInventoryUnitCost()));
                }
            }
            List<ProjectOutsourcingAllocationService.VirtualOutflowAllocation> planned;
            try {
                planned = allocationService.allocateVirtualOutflow(item.getQuantity(), candidates);
            } catch (ServiceException ex) {
                if (!OUTSOURCING_QUANTITY_EXCEEDED.getCode().equals(ex.getCode())) {
                    throw ex;
                }
                BigDecimal available = candidates.stream()
                        .map(value -> value.getIssuedQuantity().subtract(value.getAllocatedQuantity()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                throw exception0(ex.getCode(),
                        "材料数量超过已确认发料的剩余额度：本次填写 {}，剩余可处理 {}。请核对本次实际耗用、余料退回或返修收回数量；未确认的发料不计入额度。",
                        item.getQuantity().stripTrailingZeros().toPlainString(),
                        available.stripTrailingZeros().toPlainString());
            }
            for (ProjectOutsourcingAllocationService.VirtualOutflowAllocation value : planned) {
                virtualAllocations.add(ProjectOutsourcingVirtualOutflowAllocationDO.builder()
                        .outflowType(OUTFLOW_TYPE).outflowId(receiptId).outflowItemId(item.getId())
                        .sourceIssueItemId(value.getSourceIssueItemId())
                        .sourceStockLedgerId(value.getSourceStockLedgerId()).quantity(value.getQuantity())
                        .unitCost(value.getUnitCost()).amount(value.getAmount()).build());
                allocationItemIds.add(item.getId());
                ConfirmedAllocationTotals allocated = allocatedByIssueItem.getOrDefault(
                        value.getSourceIssueItemId(), new ConfirmedAllocationTotals(zeroQuantity(), zeroMoney()));
                allocatedByIssueItem.put(value.getSourceIssueItemId(), new ConfirmedAllocationTotals(
                        allocated.getQuantity().add(value.getQuantity()),
                        allocated.getAmount().add(value.getAmount())));
            }
        }

        List<ProjectOutsourcingReceiptConsumptionMappingDO> resolvedMappings = fifoMappingResolver.resolve(
                receiptId, mappings, receiptItemById, virtualAllocations);
        List<OutputCostSegment> outputCostSegments = receiptCostPolicy.bindExplicitMappings(
                receiptId, resolvedMappings, receiptItemById, virtualAllocations);
        Map<Long, BigDecimal> outputQuantityById = outputQuantities(orderedItems);
        Map<Long, ProjectOutsourcingAllocationService.ServiceAmounts> serviceAmounts =
                calculateServiceAmounts(outputQuantityById, receiptItemById, orderItemById);
        ProjectOutsourcingReceiptCostPolicy.CostPlan costPlan = receiptCostPolicy.calculateCosts(
                virtualAllocations, outputCostSegments, outputQuantityById, serviceAmounts, false);
        List<ProjectStockMutationDTO> stockMutations = buildStockMutations(
                order, orderedItems, virtualAllocations, allocationItemIds, costPlan);
        return PreparedPosting.builder().stockMutations(stockMutations)
                .virtualAllocations(virtualAllocations)
                .resolvedMappings(resolvedMappings)
                .outputCostSegments(outputCostSegments)
                .outputQuantityById(outputQuantityById).serviceAmountsByOutput(serviceAmounts).build();
    }

    @Override
    public List<ProjectOutsourcingOutputCostAllocationDO> buildOutputCostRows(
            PreparedPosting prepared,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> persistedAllocations) {
        if (prepared == null || persistedAllocations == null
                || prepared.getVirtualAllocations() == null
                || prepared.getVirtualAllocations().size() != persistedAllocations.size()
                || prepared.getOutputCostSegments() == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        for (int i = 0; i < persistedAllocations.size(); i++) {
            ProjectOutsourcingVirtualOutflowAllocationDO expected = prepared.getVirtualAllocations().get(i);
            ProjectOutsourcingVirtualOutflowAllocationDO actual = persistedAllocations.get(i);
            if (actual == null || actual.getId() == null
                    || !sameAllocation(expected, actual)) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
        }
        ProjectOutsourcingReceiptCostPolicy.CostPlan costPlan = receiptCostPolicy.calculateCosts(persistedAllocations,
                prepared.getOutputCostSegments(), prepared.getOutputQuantityById(),
                prepared.getServiceAmountsByOutput(), true);
        List<ProjectOutsourcingOutputCostAllocationDO> result = new ArrayList<>();
        for (ProjectOutsourcingAllocationService.OutputCostPersistenceRow row : costPlan.getPersistenceRows()) {
            result.add(ProjectOutsourcingOutputCostAllocationDO.builder()
                    .outputReceiptItemId(row.getOutputReceiptItemId())
                    .consumptionAllocationId(row.getConsumptionAllocationId())
                    .allocatedInputQuantity(row.getAllocatedInputQuantity())
                    .allocatedInputCost(row.getAllocatedInputCost()).outputQuantity(row.getOutputQuantity())
                    .serviceGrossAmount(row.getServiceGrossAmount()).serviceNetAmount(row.getServiceNetAmount())
                    .serviceTaxAmount(row.getServiceTaxAmount()).outputUnitCost(row.getOutputUnitCost())
                    .roundingRemainder(row.getRoundingRemainder()).build());
        }
        return result;
    }

    private Map<Long, ProjectOutsourcingAllocationService.ServiceAmounts> calculateServiceAmounts(
            Map<Long, BigDecimal> outputQuantityById,
            Map<Long, ProjectOutsourcingReceiptItemDO> receiptItemById,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItemById) {
        if (outputQuantityById.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> orderItemIds = new ArrayList<>();
        for (Long outputId : outputQuantityById.keySet()) {
            orderItemIds.add(receiptItemById.get(outputId).getOrderItemId());
        }
        Collections.sort(orderItemIds);
        List<ProjectOutsourcingReceiptServiceFactDO> facts = outputCostAllocationMapper
                .selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(orderItemIds);
        Map<Long, ProjectOutsourcingReceiptServiceFactDO> factByOrderItem = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptServiceFactDO fact : facts) {
            if (fact == null || fact.getOrderItemId() == null
                    || factByOrderItem.put(fact.getOrderItemId(), fact) != null) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        Map<Long, ProjectOutsourcingAllocationService.CumulativeServiceFacts> cumulativeByOrderItem =
                new LinkedHashMap<>();
        for (Map.Entry<Long, ProjectOutsourcingReceiptServiceFactDO> entry : factByOrderItem.entrySet()) {
            ProjectOutsourcingReceiptServiceFactDO fact = entry.getValue();
            cumulativeByOrderItem.put(entry.getKey(),
                    new ProjectOutsourcingAllocationService.CumulativeServiceFacts(
                            fact.getReceiptQuantity(), fact.getGrossAmount(),
                            fact.getNetAmount(), fact.getTaxAmount()));
        }
        List<Long> outputIds = new ArrayList<>(outputQuantityById.keySet());
        Collections.sort(outputIds);
        Map<Long, ProjectOutsourcingAllocationService.ServiceAmounts> result = new LinkedHashMap<>();
        for (Long outputId : outputIds) {
            BigDecimal outputQuantity = outputQuantityById.get(outputId);
            ProjectOutsourcingReceiptItemDO receiptItem = receiptItemById.get(outputId);
            ProjectOutsourcingOrderItemDO orderItem = orderItemById.get(receiptItem.getOrderItemId());
            if (orderItem == null || !"PROCESSED_OUTPUT".equals(orderItem.getSettlementBasis())
                    || orderItem.getSettlementQuantity() == null || orderItem.getTaxIncludedUnitPrice() == null
                    || orderItem.getTaxRate() == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            ProjectOutsourcingAllocationService.CumulativeServiceFacts cumulative = cumulativeByOrderItem
                    .getOrDefault(orderItem.getId(),
                            new ProjectOutsourcingAllocationService.CumulativeServiceFacts(
                                    zeroQuantity(), zeroMoney(), zeroMoney(), zeroMoney()));
            BigDecimal releasedGross = orderItem.getSettlementQuantity()
                    .multiply(orderItem.getTaxIncludedUnitPrice()).setScale(2, RoundingMode.HALF_UP);
            ProjectOutsourcingAllocationService.ServiceAmounts amounts = allocationService.calculateServiceAmounts(
                    new ProjectOutsourcingAllocationService.ServiceLineFacts(
                            orderItem.getSettlementQuantity(), releasedGross, orderItem.getTaxRate()),
                    cumulative, outputQuantity);
            result.put(outputId, amounts);
            cumulativeByOrderItem.put(orderItem.getId(),
                    new ProjectOutsourcingAllocationService.CumulativeServiceFacts(
                            cumulative.getReceiptQuantity().add(outputQuantity),
                            cumulative.getGrossAmount().add(amounts.getGrossAmount()),
                            cumulative.getNetAmount().add(amounts.getNetAmount()),
                            cumulative.getTaxAmount().add(amounts.getTaxAmount())));
        }
        return result;
    }

    private List<ProjectStockMutationDTO> buildStockMutations(ProjectOutsourcingOrderDO order,
            List<ProjectOutsourcingReceiptItemDO> items,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations,
            List<Long> allocationItemIds, ProjectOutsourcingReceiptCostPolicy.CostPlan costPlan) {
        List<ProjectStockMutationDTO> result = new ArrayList<>();
        // Materials already left the only warehouse on issue; usage only freezes allocation facts.
        Map<Long, ProjectOutsourcingAllocationService.OutputCostAllocation> outputCostById = new LinkedHashMap<>();
        for (ProjectOutsourcingAllocationService.OutputCostAllocation cost : costPlan.getOutputCosts()) {
            outputCostById.put(cost.getOutputReceiptItemId(), cost);
        }
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (item.getTargetWarehouseCode() == null) {
                continue;
            }
            MoneyValue value;
            if ("PROCESSED_OUTPUT".equals(item.getItemType())) {
                ProjectOutsourcingAllocationService.OutputCostAllocation cost = outputCostById.get(item.getId());
                if (cost == null) {
                    throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
                }
                BigDecimal amount = item.getQuantity().multiply(cost.getOutputUnitCost())
                        .setScale(2, RoundingMode.HALF_UP)
                        .add(costPlan.getRounding().get(item.getId()));
                value = new MoneyValue(cost.getOutputUnitCost(), amount);
            } else {
                value = allocationValue(item.getId(), item.getQuantity(), allocations, allocationItemIds);
            }
            result.add(mutation(order, item, "IN", "default", "默认仓库",
                    value, "TGT", false));
        }
        return result;
    }

    private ProjectStockMutationDTO mutation(ProjectOutsourcingOrderDO order,
            ProjectOutsourcingReceiptItemDO item, String direction, String warehouseCode, String warehouseName,
            MoneyValue value, String leg, boolean existingScopeRequired) {
        return ProjectStockMutationDTO.builder().materialId(item.getMaterialId()).projectId(order.getProjectId())
                .warehouseCode(warehouseCode).warehouseName(warehouseName).direction(direction)
                .quantity(item.getQuantity()).unit(item.getUnitSnapshot()).unitPrice(value.unitCost)
                .amount(value.amount).idempotencyKey("OSR:" + item.getReceiptId() + ":" + item.getId()
                + ":" + leg + ":P").existingScopeRequired(existingScopeRequired).build();
    }

    private MoneyValue allocationValue(Long itemId, BigDecimal quantity,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations, List<Long> allocationItemIds) {
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal allocatedQuantity = BigDecimal.ZERO;
        for (int i = 0; i < allocations.size(); i++) {
            if (Objects.equals(itemId, allocationItemIds.get(i))) {
                allocatedQuantity = allocatedQuantity.add(allocations.get(i).getQuantity());
                amount = amount.add(allocations.get(i).getAmount());
            }
        }
        if (allocatedQuantity.compareTo(quantity) != 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        return new MoneyValue(amount.divide(quantity, 2, RoundingMode.HALF_UP), amount);
    }

    private Map<Long, BigDecimal> outputQuantities(List<ProjectOutsourcingReceiptItemDO> items) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if ("PROCESSED_OUTPUT".equals(item.getItemType())) {
                result.put(item.getId(), item.getQuantity());
            }
        }
        return result;
    }

    private Map<Long, ProjectOutsourcingOrderItemDO> indexOrderItems(
            List<ProjectOutsourcingOrderItemDO> items, Long orderId) {
        Map<Long, ProjectOutsourcingOrderItemDO> result = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (item == null || item.getId() == null || !Objects.equals(orderId, item.getOrderId())
                    || result.put(item.getId(), item) != null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
        return result;
    }

    private Map<Long, ProjectOutsourcingReceiptItemDO> indexReceiptItems(
            List<ProjectOutsourcingReceiptItemDO> items) {
        Map<Long, ProjectOutsourcingReceiptItemDO> result = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (result.put(item.getId(), item) != null) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        return result;
    }

    private void validateAndSortReceiptItems(List<ProjectOutsourcingReceiptItemDO> items) {
        Long receiptId = null;
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (item == null || item.getId() == null || item.getReceiptId() == null
                    || item.getOrderItemId() == null || item.getMaterialId() == null
                    || item.getQuantity() == null || item.getQuantity().signum() <= 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            if (receiptId == null) {
                receiptId = item.getReceiptId();
            } else if (!receiptId.equals(item.getReceiptId())) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        items.sort(Comparator.comparing(ProjectOutsourcingReceiptItemDO::getId));
    }

    private List<Long> distinctVirtualOrderItemIds(List<ProjectOutsourcingReceiptItemDO> items,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItemById) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ProjectOutsourcingReceiptItemDO item : items) {
            if (isVirtualOutflow(item.getItemType())) {
                ids.add(virtualSourceOrderItemId(item, orderItemById));
            }
        }
        List<Long> result = new ArrayList<>(ids);
        Collections.sort(result);
        return result;
    }

    private Long virtualSourceOrderItemId(ProjectOutsourcingReceiptItemDO item,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItemById) {
        if (!"REPAIRED_RETURN".equals(item.getItemType())) {
            return item.getOrderItemId();
        }
        ProjectOutsourcingOrderItemDO output = orderItemById.get(item.getOrderItemId());
        ProjectOutsourcingOrderItemDO input = output == null || output.getReturnOfItemId() == null
                ? null : orderItemById.get(output.getReturnOfItemId());
        if (input == null || !"INPUT".equals(input.getItemRole())) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        return input.getId();
    }

    private List<Long> distinctIssueItemIds(List<ProjectOutsourcingIssueLotFactDO> facts) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ProjectOutsourcingIssueLotFactDO fact : facts) {
            if (fact == null || fact.getIssueItemId() == null || !ids.add(fact.getIssueItemId())) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        return new ArrayList<>(ids);
    }

    private boolean sameAllocation(ProjectOutsourcingVirtualOutflowAllocationDO left,
                                   ProjectOutsourcingVirtualOutflowAllocationDO right) {
        return Objects.equals(left.getOutflowType(), right.getOutflowType())
                && Objects.equals(left.getOutflowId(), right.getOutflowId())
                && Objects.equals(left.getOutflowItemId(), right.getOutflowItemId())
                && Objects.equals(left.getSourceIssueItemId(), right.getSourceIssueItemId())
                && Objects.equals(left.getSourceStockLedgerId(), right.getSourceStockLedgerId())
                && decimalEquals(left.getQuantity(), right.getQuantity())
                && decimalEquals(left.getUnitCost(), right.getUnitCost())
                && decimalEquals(left.getAmount(), right.getAmount());
    }

    private boolean decimalEquals(BigDecimal left, BigDecimal right) {
        return left != null && right != null && left.compareTo(right) == 0;
    }

    private boolean isVirtualOutflow(String type) {
        return "INPUT_CONSUMPTION".equals(type) || "UNUSED_INPUT_RETURN".equals(type)
                || "REPAIRED_RETURN".equals(type);
    }

    private BigDecimal zeroQuantity() {
        return BigDecimal.ZERO.setScale(4);
    }

    private BigDecimal zeroMoney() {
        return BigDecimal.ZERO.setScale(2);
    }

    private static final class MoneyValue {
        private final BigDecimal unitCost;
        private final BigDecimal amount;

        private MoneyValue(BigDecimal unitCost, BigDecimal amount) {
            this.unitCost = unitCost;
            this.amount = amount;
        }
    }

}
