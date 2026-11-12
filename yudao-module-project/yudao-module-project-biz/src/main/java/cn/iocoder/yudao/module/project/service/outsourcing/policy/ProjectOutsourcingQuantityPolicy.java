package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderItemRoleEnum;
import org.springframework.stereotype.Component;
import cn.iocoder.yudao.framework.common.exception.ServiceException;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;

@Component
public class ProjectOutsourcingQuantityPolicy {

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("99999999999999.9999");
    private static final int MAX_SCALE = 4;

    public Map<Long, BigDecimal> validateAndAggregateCandidates(List<Candidate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        Map<Long, BigDecimal> totals = new LinkedHashMap<>();
        Set<Long> uniqueSources = new HashSet<>();
        for (Candidate candidate : candidates) {
            if (candidate == null || candidate.getOrderItemId() == null
                    || !ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(candidate.getItemRole())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            validatePositiveQuantity(candidate.getQuantity());
            if (!uniqueSources.add(candidate.getOrderItemId())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            totals.merge(candidate.getOrderItemId(), candidate.getQuantity(), BigDecimal::add);
        }
        return totals;
    }

    public void validateIssueCandidate(ProjectOutsourcingOrderItemDO orderItem, BigDecimal confirmedNet,
                                       BigDecimal candidate, String rowLabel) {
        if (orderItem == null
                || !ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(orderItem.getItemRole())) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        validatePositiveQuantity(candidate);
        try {
            validateNetIssued(orderItem.getPlannedQuantity(), zeroIfNull(orderItem.getCancelledQuantity()),
                    confirmedNet, candidate);
        } catch (ServiceException error) {
            if (!OUTSOURCING_QUANTITY_EXCEEDED.getCode().equals(error.getCode())) throw error;
            BigDecimal remaining = orderItem.getPlannedQuantity()
                    .subtract(zeroIfNull(orderItem.getCancelledQuantity())).subtract(confirmedNet);
            throw new ServiceException(error.getCode(),
                    "外协发出确认失败：" + rowLabel + "，填写 " + candidate.stripTrailingZeros().toPlainString()
                            + "，剩余可发 " + remaining.stripTrailingZeros().toPlainString());
        }
    }

    public void validateNetIssued(BigDecimal planned, BigDecimal cancelled, BigDecimal confirmedNet,
                                  BigDecimal candidate) {
        if (planned == null || cancelled == null || confirmedNet == null || candidate == null
                || planned.signum() < 0 || cancelled.signum() < 0 || cancelled.compareTo(planned) > 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        BigDecimal netIssued = confirmedNet.add(candidate);
        if (netIssued.signum() < 0) {
            throw exception(OUTSOURCING_QUANTITY_NOT_BALANCED);
        }
        if (netIssued.compareTo(planned.subtract(cancelled)) > 0) {
            throw exception(OUTSOURCING_QUANTITY_EXCEEDED);
        }
    }

    private static void validatePositiveQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.scale() > MAX_SCALE
                || quantity.compareTo(MAX_QUANTITY) > 0) {
            throw exception(OUTSOURCING_QUANTITY_INVALID);
        }
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public static final class Candidate {

        private final Long orderItemId;
        private final String itemRole;
        private final String sourceWarehouseCode;
        private final BigDecimal quantity;

        public Candidate(Long orderItemId, String itemRole, String sourceWarehouseCode, BigDecimal quantity) {
            this.orderItemId = orderItemId;
            this.itemRole = itemRole;
            this.sourceWarehouseCode = sourceWarehouseCode;
            this.quantity = quantity;
        }

        public Long getOrderItemId() {
            return orderItemId;
        }

        public String getItemRole() {
            return itemRole;
        }

        public String getSourceWarehouseCode() {
            return sourceWarehouseCode;
        }

        public BigDecimal getQuantity() {
            return quantity;
        }

    }

}
