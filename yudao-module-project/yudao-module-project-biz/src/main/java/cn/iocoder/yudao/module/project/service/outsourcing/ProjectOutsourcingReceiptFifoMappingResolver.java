package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;

/**
 * Resolves draft input-item demands against the actual locked FIFO consumption allocations.
 * Existing explicit batch mappings retain their meaning and reserve their quantities first.
 */
@Component
public class ProjectOutsourcingReceiptFifoMappingResolver {

    public List<ProjectOutsourcingReceiptConsumptionMappingDO> resolve(Long receiptId,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings,
            Map<Long, ProjectOutsourcingReceiptItemDO> receiptItems,
            List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations) {
        if (mappings.stream().noneMatch(value -> value != null && value.getSourceIssueItemId() == null)) {
            return mappings;
        }
        Map<Long, Source> sources = new LinkedHashMap<>();
        for (ProjectOutsourcingVirtualOutflowAllocationDO allocation : allocations) {
            ProjectOutsourcingReceiptItemDO item = receiptItems.get(allocation.getOutflowItemId());
            if (item == null || !"INPUT_CONSUMPTION".equals(item.getItemType())) {
                continue;
            }
            Source source = sources.get(allocation.getSourceIssueItemId());
            if (source == null) {
                sources.put(allocation.getSourceIssueItemId(),
                        new Source(item.getOrderItemId(), allocation.getQuantity()));
            } else {
                if (!Objects.equals(source.orderItemId, item.getOrderItemId())) {
                    throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
                }
                source.remaining = source.remaining.add(allocation.getQuantity());
            }
        }
        List<ProjectOutsourcingReceiptConsumptionMappingDO> ordered = new ArrayList<>(mappings);
        Set<String> keys = new HashSet<>();
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : ordered) {
            ProjectOutsourcingReceiptItemDO output = mapping == null ? null
                    : receiptItems.get(mapping.getOutputReceiptItemId());
            if (mapping == null || !Objects.equals(receiptId, mapping.getReceiptId())
                    || output == null || !"PROCESSED_OUTPUT".equals(output.getItemType())
                    || mapping.getSortNo() == null || mapping.getQuantity() == null
                    || mapping.getQuantity().signum() <= 0
                    || mapping.getSourceIssueItemId() == null && mapping.getSourceOrderItemId() == null) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            String sourceKey = mapping.getSourceIssueItemId() == null
                    ? "ORDER:" + mapping.getSourceOrderItemId() : "ISSUE:" + mapping.getSourceIssueItemId();
            if (!keys.add(mapping.getOutputReceiptItemId() + ":" + sourceKey)) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        ordered.sort(Comparator.comparing(ProjectOutsourcingReceiptConsumptionMappingDO::getOutputReceiptItemId)
                .thenComparing(ProjectOutsourcingReceiptConsumptionMappingDO::getSortNo));
        Map<String, ProjectOutsourcingReceiptConsumptionMappingDO> result = new LinkedHashMap<>();
        // Reserve legacy explicit declarations before resolving any automatic demands.
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : ordered) {
            if (mapping.getSourceIssueItemId() == null) {
                continue;
            }
            Source source = sources.get(mapping.getSourceIssueItemId());
            if (source == null || source.remaining.compareTo(mapping.getQuantity()) < 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
            source.remaining = source.remaining.subtract(mapping.getQuantity());
            append(result, mapping, mapping.getSourceIssueItemId(), source.orderItemId, mapping.getQuantity());
        }
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : ordered) {
            if (mapping.getSourceIssueItemId() != null) {
                continue;
            }
            BigDecimal remaining = mapping.getQuantity();
            for (Map.Entry<Long, Source> entry : sources.entrySet()) {
                Source source = entry.getValue();
                if (!Objects.equals(source.orderItemId, mapping.getSourceOrderItemId())
                        || source.remaining.signum() == 0) {
                    continue;
                }
                BigDecimal quantity = remaining.min(source.remaining);
                append(result, mapping, entry.getKey(), source.orderItemId, quantity);
                source.remaining = source.remaining.subtract(quantity);
                remaining = remaining.subtract(quantity);
                if (remaining.signum() == 0) {
                    break;
                }
            }
            if (remaining.signum() != 0) {
                throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
            }
        }
        List<ProjectOutsourcingReceiptConsumptionMappingDO> resolved = new ArrayList<>(result.values());
        Map<Long, Integer> sortNumbers = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : resolved) {
            int sortNo = sortNumbers.getOrDefault(mapping.getOutputReceiptItemId(), 0);
            mapping.setSortNo(sortNo);
            sortNumbers.put(mapping.getOutputReceiptItemId(), sortNo + 1);
        }
        return resolved;
    }

    private void append(Map<String, ProjectOutsourcingReceiptConsumptionMappingDO> result,
            ProjectOutsourcingReceiptConsumptionMappingDO demand, Long issueItemId,
            Long orderItemId, BigDecimal quantity) {
        String key = demand.getOutputReceiptItemId() + ":" + issueItemId;
        ProjectOutsourcingReceiptConsumptionMappingDO existing = result.get(key);
        if (existing != null) {
            existing.setQuantity(existing.getQuantity().add(quantity));
            return;
        }
        result.put(key, ProjectOutsourcingReceiptConsumptionMappingDO.builder()
                .receiptId(demand.getReceiptId()).outputReceiptItemId(demand.getOutputReceiptItemId())
                .sourceIssueItemId(issueItemId).sourceOrderItemId(orderItemId)
                .quantity(quantity).build());
    }

    private static final class Source {
        private final Long orderItemId;
        private BigDecimal remaining;

        private Source(Long orderItemId, BigDecimal remaining) {
            this.orderItemId = orderItemId;
            this.remaining = remaining;
        }
    }
}
