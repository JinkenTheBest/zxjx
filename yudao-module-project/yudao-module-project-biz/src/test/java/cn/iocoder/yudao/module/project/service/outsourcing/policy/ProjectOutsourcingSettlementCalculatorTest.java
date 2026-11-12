package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectOutsourcingSettlementCalculatorTest {

    private final ProjectOutsourcingSettlementCalculator calculator =
            new ProjectOutsourcingSettlementCalculator();

    @Test
    void calculateServiceLine_roundsGrossNetAndTaxAtLineLevel() {
        ProjectOutsourcingSettlementCalculator.MoneyLine line = calculator.calculateServiceLine(
                new BigDecimal("3.0000"), new BigDecimal("11.11"), new BigDecimal("13.0000"));

        assertMoney("33.33", line.getGrossAmount());
        assertMoney("29.50", line.getNetAmount());
        assertMoney("3.83", line.getTaxAmount());
    }

    @Test
    void summarize_keepsLossResponsibilitiesSeparateAndRejectsNegativePayable() {
        ProjectOutsourcingSettlementCalculator.Summary positive = calculator.summarize(
                Collections.singletonList(new ProjectOutsourcingSettlementCalculator.MoneyLine(
                        new BigDecimal("100.00"), new BigDecimal("88.50"), new BigDecimal("11.50"))),
                new BigDecimal("20.00"), new BigDecimal("30.00"), new BigDecimal("-5.00"));

        assertMoney("20.00", positive.getCompanyLossCost());
        assertMoney("30.00", positive.getVendorLossDeduction());
        assertMoney("65.00", positive.getPayableAmount());

        assertThrows(ServiceException.class, () -> calculator.summarize(
                Collections.singletonList(new ProjectOutsourcingSettlementCalculator.MoneyLine(
                        new BigDecimal("10.00"), new BigDecimal("8.85"), new BigDecimal("1.15"))),
                BigDecimal.ZERO, new BigDecimal("20.00"), new BigDecimal("-1.00")));
    }

    @Test
    void calculateServiceLine_rejectsTaxAboveOneHundredAndSchemaScaleOverflow() {
        assertThrows(ServiceException.class, () -> calculator.calculateServiceLine(
                BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("100.0001")));
        assertThrows(ServiceException.class, () -> calculator.calculateServiceLine(
                new BigDecimal("1.00001"), BigDecimal.ONE, BigDecimal.ZERO));
        assertThrows(ServiceException.class, () -> calculator.calculateServiceLine(
                BigDecimal.ONE, new BigDecimal("1.001"), BigDecimal.ZERO));
        assertThrows(ServiceException.class, () -> calculator.calculateServiceLine(
                BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("1.00001")));
    }

    @Test
    void calculateAndSummarize_rejectDecimalAmountOverflowWithoutTruncation() {
        assertThrows(ServiceException.class, () -> calculator.calculateServiceLine(
                new BigDecimal("99999999999999.9999"), new BigDecimal("9999999999999999.99"),
                BigDecimal.ZERO));
        assertThrows(ServiceException.class, () -> calculator.summarize(
                Collections.singletonList(new ProjectOutsourcingSettlementCalculator.MoneyLine(
                        new BigDecimal("1.001"), new BigDecimal("1.00"), new BigDecimal("0.001"))),
                ZERO, ZERO, ZERO));
        assertThrows(ServiceException.class, () -> calculator.summarize(
                Collections.emptyList(), ZERO, ZERO, new BigDecimal("0.001")));
    }

    @Test
    void decimalValidation_acceptsLosslessTrailingZerosScientificNotationAndExtremeZeroScale() {
        ProjectOutsourcingSettlementCalculator.MoneyLine line = calculator.calculateServiceLine(
                new BigDecimal("1.00000"), new BigDecimal("1.2300E+2"), new BigDecimal("0E+100"));
        assertMoney("123.00", line.getGrossAmount());

        ProjectOutsourcingSettlementCalculator.Summary summary = calculator.summarize(
                Collections.singletonList(new ProjectOutsourcingSettlementCalculator.MoneyLine(
                        new BigDecimal("1.000"), new BigDecimal("0.8000"), new BigDecimal("0.2000"))),
                new BigDecimal("0E+100"), new BigDecimal("0.000"), new BigDecimal("0.0000"));
        assertMoney("1.00", summary.getPayableAmount());
    }

    @Test
    void summarize_acceptsSignedLineTaxCorrectionWhenFinalTaxIsNonnegative() {
        ProjectOutsourcingSettlementCalculator.Summary summary = calculator.summarize(java.util.Arrays.asList(
                        new ProjectOutsourcingSettlementCalculator.MoneyLine(
                                new BigDecimal("9.99"), new BigDecimal("10.00"), new BigDecimal("-0.01")),
                        new ProjectOutsourcingSettlementCalculator.MoneyLine(
                                new BigDecimal("1.01"), new BigDecimal("0.89"), new BigDecimal("0.12"))),
                ZERO, ZERO, ZERO);
        assertMoney("0.11", summary.getServiceTaxAmount());
    }

    @Test
    void summarize_rejectsNegativeFinalTax() {
        assertThrows(ServiceException.class, () -> calculator.summarize(
                Collections.singletonList(new ProjectOutsourcingSettlementCalculator.MoneyLine(
                        new BigDecimal("9.99"), new BigDecimal("10.00"), new BigDecimal("-0.01"))),
                ZERO, ZERO, ZERO));
    }

    @Test
    void negativePayableExplainsAmountsInChinese() {
        ServiceException error = assertThrows(ServiceException.class, () -> calculator.summarize(
                Collections.singletonList(calculator.calculateServiceLine(BigDecimal.ONE,
                        new BigDecimal("9.99"), BigDecimal.ZERO)),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("-20")));
        assertEquals("外协对账确认失败：应付金额 -10.01 元不能为负数（服务费 9.99 元，供应商损耗扣款 0.00 元，调整金额 -20.00 元）", error.getMessage());
    }

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
