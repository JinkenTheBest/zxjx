package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;

/**
 * Deterministic monetary calculations for outsourcing reconciliation.
 */
@Component
public class ProjectOutsourcingSettlementCalculator {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");

    public MoneyLine calculateServiceLine(BigDecimal quantity, BigDecimal taxIncludedUnitPrice,
                                          BigDecimal taxRate) {
        requirePositive(quantity, "settlement quantity");
        requireNonNegative(taxIncludedUnitPrice, "tax included unit price");
        requireNonNegative(taxRate, "tax rate");
        quantity = normalizeDecimal(quantity, 18, 4, "settlement quantity");
        taxIncludedUnitPrice = normalizeDecimal(taxIncludedUnitPrice, 18, 2,
                "tax included unit price");
        taxRate = normalizeDecimal(taxRate, 8, 4, "tax rate");
        if (taxRate.compareTo(ONE_HUNDRED) > 0) {
            throw invalid("tax rate must not exceed 100");
        }
        BigDecimal rawGross = quantity.multiply(taxIncludedUnitPrice);
        BigDecimal gross = rawGross.setScale(2, RoundingMode.HALF_UP);
        requireMoney(gross, "service gross amount", false);
        BigDecimal divisor = BigDecimal.ONE.add(taxRate.divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP));
        BigDecimal net = gross.divide(divisor, 2, RoundingMode.HALF_UP);
        BigDecimal tax = gross.subtract(net);
        requireMoney(net, "service net amount", false);
        requireMoney(tax, "service tax amount", false);
        return new MoneyLine(gross, net, tax);
    }

    public Summary summarize(List<MoneyLine> serviceLines, BigDecimal companyLossCost,
                             BigDecimal vendorLossDeduction, BigDecimal adjustmentAmount) {
        if (serviceLines == null) {
            throw invalid("service lines must not be null");
        }
        requireNonNegative(companyLossCost, "company loss cost");
        requireNonNegative(vendorLossDeduction, "vendor loss deduction");
        if (adjustmentAmount == null) {
            adjustmentAmount = ZERO_MONEY;
        }
        requireMoney(companyLossCost, "company loss cost", false);
        requireMoney(vendorLossDeduction, "vendor loss deduction", false);
        requireMoney(adjustmentAmount, "adjustment amount", true);
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        for (MoneyLine line : serviceLines) {
            if (line == null || line.grossAmount == null || line.netAmount == null || line.taxAmount == null
                    || line.grossAmount.signum() < 0 || line.netAmount.signum() < 0
                    || line.netAmount.add(line.taxAmount).compareTo(line.grossAmount) != 0) {
                throw invalid("service line totals are invalid");
            }
            requireMoney(line.grossAmount, "service gross amount", false);
            requireMoney(line.netAmount, "service net amount", false);
            requireMoney(line.taxAmount, "service tax amount", true);
            gross = gross.add(line.grossAmount);
            net = net.add(line.netAmount);
            tax = tax.add(line.taxAmount);
            requireMoney(gross, "service gross total", false);
            requireMoney(net, "service net total", false);
            requireMoney(tax, "service tax total", true);
        }
        requireMoney(tax, "service tax total", false);
        BigDecimal payable = gross.subtract(vendorLossDeduction).add(adjustmentAmount);
        if (payable.signum() < 0) {
            throw invalid("外协对账确认失败：应付金额 " + toMoneyScale(payable).toPlainString()
                    + " 元不能为负数（服务费 " + toMoneyScale(gross).toPlainString()
                    + " 元，供应商损耗扣款 " + toMoneyScale(vendorLossDeduction).toPlainString()
                    + " 元，调整金额 " + toMoneyScale(adjustmentAmount).toPlainString() + " 元）");
        }
        requireMoney(payable, "payable amount", false);
        return new Summary(toMoneyScale(gross), toMoneyScale(net), toMoneyScale(tax),
                toMoneyScale(companyLossCost), toMoneyScale(vendorLossDeduction),
                toMoneyScale(adjustmentAmount), toMoneyScale(payable));
    }

    private void requirePositive(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0) {
            throw invalid(field + " must be positive");
        }
    }

    private void requireNonNegative(BigDecimal value, String field) {
        if (value == null || value.signum() < 0) {
            throw invalid(field + " must be nonnegative");
        }
    }

    private void requireMoney(BigDecimal value, String field, boolean signed) {
        if (value == null || !signed && value.signum() < 0) {
            throw invalid(field + " has an invalid sign");
        }
        normalizeDecimal(value, 18, 2, field);
    }

    private BigDecimal normalizeDecimal(BigDecimal value, int precision, int scale, String field) {
        if (value == null) {
            throw invalid(field + " must not be null");
        }
        BigDecimal normalized;
        try {
            normalized = value.setScale(scale, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw invalid(field + " exceeds schema scale");
        }
        if (normalized.precision() > precision) {
            throw invalid(field + " exceeds schema precision");
        }
        return normalized;
    }

    private BigDecimal toMoneyScale(BigDecimal value) {
        return normalizeDecimal(value, 18, 2, "money value");
    }

    private ServiceException invalid(String message) {
        return new ServiceException(OUTSOURCING_SETTLEMENT_INVALID.getCode(), message);
    }

    @Getter
    @AllArgsConstructor
    public static final class MoneyLine {
        private final BigDecimal grossAmount;
        private final BigDecimal netAmount;
        private final BigDecimal taxAmount;
    }

    @Getter
    @AllArgsConstructor
    public static final class Summary {
        private final BigDecimal serviceGrossAmount;
        private final BigDecimal serviceNetAmount;
        private final BigDecimal serviceTaxAmount;
        private final BigDecimal companyLossCost;
        private final BigDecimal vendorLossDeduction;
        private final BigDecimal adjustmentAmount;
        private final BigDecimal payableAmount;
    }

}
