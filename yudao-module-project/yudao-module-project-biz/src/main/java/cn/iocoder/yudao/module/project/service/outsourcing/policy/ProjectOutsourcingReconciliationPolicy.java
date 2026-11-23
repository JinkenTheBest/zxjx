package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingLossResponsibilityEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;

@Component
@Slf4j
public class ProjectOutsourcingReconciliationPolicy {

    public static final List<String> DRAFTABLE_ORDER_STATUSES = Collections.unmodifiableList(
            Arrays.asList("IN_PROGRESS", "PARTIALLY_RECEIVED", "PENDING_RECONCILIATION"));
    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");

    public void normalizeCreate(ProjectOutsourcingReconciliationCreateDTO request, Long operatorUserId) {
        if (request == null || !isPositive(operatorUserId) || !isPositive(request.getOrderId())) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        request.setReconciliationNo(requireText(request.getReconciliationNo(), 64,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID));
        request.setRequestId(requireText(request.getRequestId(), 100,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID));
        request.setRemark(requireText(request.getRemark(), 500,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID));
        normalizeFinancialInputs(request.getLosses(), request.getAdjustmentAmount(), request.getAdjustmentReason());
        request.setLosses(emptyLosses(request.getLosses()));
        request.setAdjustmentAmount(normalizeAdjustment(request.getAdjustmentAmount()));
        request.setFinalPayableAmount(normalizeFinalPayable(request.getFinalPayableAmount(), request.getAdjustmentAmount()));
        if (request.getFinalTaxRate() != null) {
            request.setFinalTaxRate(ProjectTaxMoney.rate(request.getFinalTaxRate(), "外协对账最终应付"));
        }
        request.setAdjustmentReason(normalizeAdjustmentReason(request.getAdjustmentAmount(),
                request.getAdjustmentReason()));
    }

    public void normalizeUpdate(ProjectOutsourcingReconciliationUpdateDTO request, Long operatorUserId) {
        if (request == null || !isPositive(operatorUserId) || !isPositive(request.getId())) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        request.setRequestId(requireText(request.getRequestId(), 100,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID));
        request.setRemark(optionalText(request.getRemark(), 500));
        normalizeFinancialInputs(request.getLosses(), request.getAdjustmentAmount(), request.getAdjustmentReason());
        request.setLosses(emptyLosses(request.getLosses()));
        request.setAdjustmentAmount(normalizeAdjustment(request.getAdjustmentAmount()));
        request.setFinalPayableAmount(normalizeFinalPayable(request.getFinalPayableAmount(), request.getAdjustmentAmount()));
        if (request.getFinalTaxRate() != null) {
            request.setFinalTaxRate(ProjectTaxMoney.rate(request.getFinalTaxRate(), "外协对账最终应付"));
        }
        request.setAdjustmentReason(normalizeAdjustmentReason(request.getAdjustmentAmount(),
                request.getAdjustmentReason()));
    }

    public String normalizeAction(Long id, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        if (!isPositive(id) || action == null || !isPositive(operatorUserId)) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        action.setRequestId(requireText(action.getRequestId(), 100,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID));
        action.setReason(requireText(action.getReason(), 500,
                OUTSOURCING_RECONCILIATION_STATUS_INVALID));
        return action.getReason();
    }

    public void validateLossInputs(List<ProjectOutsourcingReconciliationLossDTO> losses,
                                   Map<Long, ProjectOutsourcingOrderItemDO> itemById) {
        for (ProjectOutsourcingReconciliationLossDTO loss : losses) {
            ProjectOutsourcingOrderItemDO item = itemById.get(loss.getOrderItemId());
            if (item == null || !"INPUT".equals(item.getItemRole())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
    }

    public void validatePersistedLosses(List<ProjectOutsourcingReconciliationLossDO> losses,
                                        Map<Long, ProjectOutsourcingOrderItemDO> itemById) {
        for (ProjectOutsourcingReconciliationLossDO loss : losses) {
            ProjectOutsourcingOrderItemDO item = itemById.get(loss.getOrderItemId());
            if (loss.getId() == null || item == null || !"INPUT".equals(item.getItemRole())
                    || loss.getQuantity() == null || loss.getQuantity().signum() <= 0
                    || !ProjectOutsourcingLossResponsibilityEnum.isValid(loss.getResponsibility())
                    || trimUnicode(loss.getReason()) == null) {
                throw invalid("persisted loss is invalid");
            }
        }
    }

    public void requireDraftableOrder(ProjectOutsourcingOrderDO order) {
        if (!DRAFTABLE_ORDER_STATUSES.contains(order.getStatus())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    public BigDecimal resolveFinalTaxRate(ProjectOutsourcingReconciliationDO draft, BigDecimal requestedRate) {
        BigDecimal storedRate = draft == null ? null : draft.getFinalTaxRate();
        BigDecimal rate = ProjectTaxMoney.resolveRate(storedRate, requestedRate, "外协对账最终应付");
        if (draft != null && draft.getFinalPayableAmount() == null && rate.signum() > 0) {
            throw invalidFinalPayable("旧对账草稿请沿用原调整金额");
        }
        return rate;
    }

    public void requireFinalPayableAmount(BigDecimal value) {
        if (value == null) {
            throw invalidFinalPayable("请填写最终含税应付金额");
        }
    }

    public void requireSameAmountMode(ProjectOutsourcingReconciliationDO draft, BigDecimal finalPayableAmount) {
        if (draft.getFinalPayableAmount() == null) {
            if (finalPayableAmount != null) {
                throw invalidFinalPayable("旧对账草稿请沿用原调整金额");
            }
        } else {
            requireFinalPayableAmount(finalPayableAmount);
        }
    }

    public void requireSameContext(ProjectOutsourcingReconciliationDO visible,
            ProjectOutsourcingReconciliationDO locked, ProjectOutsourcingOrderDO order) {
        if (!Objects.equals(visible.getOrderId(), locked.getOrderId())
                || !Objects.equals(visible.getProjectId(), locked.getProjectId())
                || !Objects.equals(locked.getOrderId(), order.getId())
                || !Objects.equals(locked.getProjectId(), order.getProjectId())) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
    }

    public void requireDraft(ProjectOutsourcingReconciliationDO value) {
        if (!"DRAFT".equals(value.getStatus()) || !Objects.equals(1, value.getActiveSlot())) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
    }

    public String requireDraftAdjustment(BigDecimal amount,
            List<ProjectOutsourcingReconciliationChargeDO> draftCharges) {
        String reason = null;
        int adjustmentRows = 0;
        for (ProjectOutsourcingReconciliationChargeDO charge : draftCharges) {
            if (!"OTHER_ADJUSTMENT".equals(charge.getChargeType())) {
                throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
            }
            adjustmentRows++;
            if (charge.getGrossAmount() == null || charge.getGrossAmount().compareTo(amount) != 0
                    || charge.getNetAmount() == null || charge.getNetAmount().compareTo(amount) != 0
                    || charge.getTaxAmount() == null || charge.getTaxAmount().signum() != 0) {
                throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
            }
            reason = requireText(charge.getRemark(), 500, OUTSOURCING_SETTLEMENT_INVALID);
        }
        if (amount.signum() == 0 && adjustmentRows != 0 || amount.signum() != 0 && adjustmentRows != 1) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        return reason;
    }

    private void normalizeFinancialInputs(List<ProjectOutsourcingReconciliationLossDTO> losses,
                                          BigDecimal adjustment, String adjustmentReason) {
        for (ProjectOutsourcingReconciliationLossDTO loss : emptyLosses(losses)) {
            if (loss == null || loss.getOrderItemId() == null || loss.getQuantity() == null
                    || loss.getQuantity().signum() <= 0 || !fits(loss.getQuantity(), 18, 4)) {
                throw invalid("loss input is invalid");
            }
            loss.setResponsibility(trimUnicode(loss.getResponsibility()));
            if (!ProjectOutsourcingLossResponsibilityEnum.isValid(loss.getResponsibility())) {
                throw invalid("loss responsibility is invalid");
            }
            loss.setReason(requireText(loss.getReason(), 500, OUTSOURCING_SETTLEMENT_INVALID));
        }
        BigDecimal normalized = normalizeAdjustment(adjustment);
        normalizeAdjustmentReason(normalized, adjustmentReason);
    }

    private BigDecimal normalizeAdjustment(BigDecimal value) {
        if (value == null) {
            return ZERO_MONEY;
        }
        try {
            BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 18) {
                throw invalid("adjustment amount exceeds schema precision");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw invalid("adjustment amount exceeds schema scale");
        }
    }

    private String normalizeAdjustmentReason(BigDecimal adjustment, String reason) {
        return adjustment.signum() != 0
                ? requireText(reason, 500, OUTSOURCING_SETTLEMENT_INVALID) : optionalText(reason, 500);
    }

    private BigDecimal normalizeFinalPayable(BigDecimal value, BigDecimal adjustment) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0 || !fits(value, 18, 2)) {
            throw invalidFinalPayable("最终含税应付金额须为非负金额，整数最多16位，小数最多2位");
        }
        if (adjustment.signum() != 0) {
            throw invalidFinalPayable("填写最终含税应付金额后请清空调整金额");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private ServiceException invalidFinalPayable(String reason) {
        log.warn("外协对账草稿保存失败：{}", reason);
        return invalid("外协对账草稿保存失败：" + reason);
    }

    private boolean fits(BigDecimal value, int precision, int scale) {
        try {
            return value.setScale(scale, RoundingMode.UNNECESSARY).precision() <= precision;
        } catch (ArithmeticException exception) {
            return false;
        }
    }

    private boolean isPositive(Long value) {
        return value != null && value > 0;
    }

    private List<ProjectOutsourcingReconciliationLossDTO> emptyLosses(
            List<ProjectOutsourcingReconciliationLossDTO> losses) {
        return losses == null ? new ArrayList<>() : losses;
    }

    private String requireText(String value, int max, ErrorCode code) {
        String normalized = trimUnicode(value);
        if (normalized == null || normalized.isEmpty()
                || normalized.codePointCount(0, normalized.length()) > max) {
            throw exception(code);
        }
        return normalized;
    }

    private String optionalText(String value, int max) {
        String normalized = trimUnicode(value);
        if (normalized != null && normalized.codePointCount(0, normalized.length()) > max) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        return normalized;
    }

    private String trimUnicode(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end && isWhitespace(value.codePointAt(start))) {
            start += Character.charCount(value.codePointAt(start));
        }
        while (start < end && isWhitespace(value.codePointBefore(end))) {
            end -= Character.charCount(value.codePointBefore(end));
        }
        return value.substring(start, end);
    }

    private boolean isWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private ServiceException invalid(String message) {
        return new ServiceException(OUTSOURCING_SETTLEMENT_INVALID.getCode(), message);
    }

}
