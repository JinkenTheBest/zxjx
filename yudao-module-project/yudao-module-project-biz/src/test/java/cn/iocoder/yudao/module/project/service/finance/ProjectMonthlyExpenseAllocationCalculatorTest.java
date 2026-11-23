package cn.iocoder.yudao.module.project.service.finance;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectMonthlyExpenseAllocationCalculatorTest {

    private final ProjectMonthlyExpenseAllocationCalculator calculator =
            new ProjectMonthlyExpenseAllocationCalculator();

    @Test
    void shouldAllocateByLaborBasisAndKeepExactTotal() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("10000.00"), Arrays.asList(basis(1L, "A", "4000"), basis(2L, "B", "8000")));

        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> rows = byCode(result);
        assertMoney("3333.33333333", rows.get("A").getAmount());
        assertMoney("6666.66666667", rows.get("B").getAmount());
        assertMoney("10000.00", result.getProjectAmount());
        assertMoney("0.00", result.getCompanyAmount());
        assertFalse(result.isCompanyAllocation());
    }

    @Test
    void shouldAddPositiveTailToSmallestCodeWhenLargestBasisTies() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("100.00"), equalBases());

        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> rows = byCode(result);
        assertMoney("33.33333334", rows.get("001").getAmount());
        assertMoney("0.00000001", rows.get("001").getTailAdjustment());
        assertMoney("33.33333333", rows.get("002").getAmount());
        assertMoney("33.33333333", rows.get("003").getAmount());
        assertEquals("001", result.getTailProjectCode());
    }

    @Test
    void shouldDeductNegativeTailFromSmallestCodeWhenLargestBasisTies() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("2.00"), equalBases());

        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> rows = byCode(result);
        assertMoney("0.66666666", rows.get("001").getAmount());
        assertMoney("-0.00000001", rows.get("001").getTailAdjustment());
        assertMoney("0.66666667", rows.get("002").getAmount());
        assertMoney("0.66666667", rows.get("003").getAmount());
        assertMoney("2.00", result.getProjectAmount());
    }

    @Test
    void shouldApplyTailToLargestBasisBeforeProjectCode() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("1.00"), Arrays.asList(basis(1L, "001", "2"), basis(2L, "002", "2"),
                        basis(3L, "003", "3")));

        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> rows = byCode(result);
        assertMoney("0.28571429", rows.get("001").getAmount());
        assertMoney("0.28571429", rows.get("002").getAmount());
        assertMoney("0.42857142", rows.get("003").getAmount());
        assertMoney("-0.00000001", rows.get("003").getTailAdjustment());
        assertEquals("003", result.getTailProjectCode());
    }

    @Test
    void shouldIgnoreZeroBasisAndExposeCalculationDetails() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("80.00"), Arrays.asList(basis(1L, "001", "0"), basis(2L, "002", "20")));

        assertEquals(1, result.getAllocations().size());
        ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation row = result.getAllocations().get(0);
        assertEquals("002", row.getProjectCode());
        assertMoney("20", row.getBasis());
        assertMoney("1", row.getRatio());
        assertMoney("80", row.getUnroundedAmount());
        assertMoney("80.00", row.getRoundedAmount());
        assertMoney("0.00", row.getTailAdjustment());
        assertMoney("80.00", row.getAmount());
    }

    @Test
    void shouldSendWholeAmountToCompanyWhenAllBasesAreZero() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("88.90"), Arrays.asList(basis(1L, "001", "0"), basis(2L, "002", "0.00")));

        assertTrue(result.isCompanyAllocation());
        assertTrue(result.getAllocations().isEmpty());
        assertMoney("0.00", result.getProjectAmount());
        assertMoney("88.90", result.getCompanyAmount());
        assertEquals(null, result.getTailProjectCode());
    }

    @Test
    void shouldDeductExcessTailWithoutMakingEqualProjectsNegative() {
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(
                money("0.00000002"), Arrays.asList(basis(4L, "004", "1"), basis(2L, "002", "1"),
                        basis(1L, "001", "1"), basis(3L, "003", "1")));

        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> rows = byCode(result);
        for (String code : Arrays.asList("001", "002")) {
            assertMoney("0.00", rows.get(code).getAmount());
            assertMoney("-0.00000001", rows.get(code).getTailAdjustment());
        }
        for (String code : Arrays.asList("003", "004")) {
            assertMoney("0.00000001", rows.get(code).getAmount());
            assertMoney("0.00", rows.get(code).getTailAdjustment());
        }
        assertEquals("001", result.getTailProjectCode());
        assertAllocationInvariant("0.00000002", result);
    }

    @Test
    void shouldDeductTailAcrossTwoHundredEqualProjects() {
        List<ProjectMonthlyExpenseAllocationCalculator.ProjectBasis> bases = new ArrayList<>();
        for (int i = 200; i >= 1; i--) {
            bases.add(basis((long) i, String.format("%03d", i), "1"));
        }
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(money("0.000001"), bases);

        assertEquals(200, result.getAllocations().size());
        for (ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation row : result.getAllocations()) {
            assertMoney("0.00000001", row.getRoundedAmount());
            assertMoney(row.getProjectId() <= 100 ? "0.00" : "0.00000001", row.getAmount());
            assertMoney(row.getProjectId() <= 100 ? "-0.00000001" : "0.00", row.getTailAdjustment());
        }
        assertEquals("001", result.getTailProjectCode());
        assertAllocationInvariant("0.000001", result);
    }

    @Test
    void shouldDeductExcessTailByBasisThenCodeRegardlessOfInputOrder() {
        List<ProjectMonthlyExpenseAllocationCalculator.ProjectBasis> bases = new ArrayList<>(Arrays.asList(
                basis(3L, "003", "20"), basis(5L, "005", "30"), basis(4L, "004", "20"),
                basis(1L, "001", "20"), basis(2L, "002", "20")));
        String total = "0.00000003";
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult result = calculator.calculate(money(total), bases);
        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> rows = byCode(result);
        for (String code : Arrays.asList("005", "001")) {
            assertMoney("0.00", rows.get(code).getAmount());
            assertMoney("-0.00000001", rows.get(code).getTailAdjustment());
        }
        for (String code : Arrays.asList("002", "003", "004")) {
            assertMoney("0.00000001", rows.get(code).getAmount());
            assertMoney("0.00", rows.get(code).getTailAdjustment());
        }
        assertEquals("005", result.getTailProjectCode());
        assertAllocationInvariant(total, result);

        Collections.reverse(bases);
        ProjectMonthlyExpenseAllocationCalculator.AllocationResult reversed = calculator.calculate(money(total), bases);
        Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> reversedRows = byCode(reversed);
        for (String code : rows.keySet()) {
            assertEquals(rows.get(code).getAmount(), reversedRows.get(code).getAmount());
            assertEquals(rows.get(code).getTailAdjustment(), reversedRows.get(code).getTailAdjustment());
        }
        assertEquals(result.getTailProjectCode(), reversed.getTailProjectCode());
        assertAllocationInvariant(total, reversed);
    }

    private void assertAllocationInvariant(String total,
            ProjectMonthlyExpenseAllocationCalculator.AllocationResult result) {
        BigDecimal sum = money("0.00");
        for (ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation row : result.getAllocations()) {
            assertTrue(row.getAmount().signum() >= 0, row.getProjectCode());
            assertEquals(8, row.getAmount().scale());
            assertEquals(8, row.getTailAdjustment().scale());
            assertEquals(row.getRoundedAmount().add(row.getTailAdjustment()), row.getAmount());
            sum = sum.add(row.getAmount());
        }
        assertMoney(total, sum);
        assertMoney(total, result.getProjectAmount());
        assertMoney("0.00", result.getCompanyAmount());
    }

    private List<ProjectMonthlyExpenseAllocationCalculator.ProjectBasis> equalBases() {
        return Arrays.asList(basis(1L, "001", "1"), basis(2L, "002", "1"), basis(3L, "003", "1"));
    }

    private ProjectMonthlyExpenseAllocationCalculator.ProjectBasis basis(Long id, String code, String amount) {
        return new ProjectMonthlyExpenseAllocationCalculator.ProjectBasis(id, code, new BigDecimal(amount));
    }

    private Map<String, ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation> byCode(
            ProjectMonthlyExpenseAllocationCalculator.AllocationResult result) {
        return result.getAllocations().stream().collect(Collectors.toMap(
                ProjectMonthlyExpenseAllocationCalculator.ProjectAllocation::getProjectCode,
                Function.identity()));
    }

    private BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
