package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.ConsumptionAllocation;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.CumulativeServiceFacts;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.FrozenOutflowAllocation;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.IssueLot;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.OutputCostAllocation;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.OutputCostPersistenceRow;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.OutputDeclaration;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.ReversalAllocation;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.RoundedOutputAmount;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.ServiceAmounts;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.ServiceLineFacts;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingAllocationService.VirtualOutflowAllocation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectOutsourcingAllocationServiceImplTest {

    private final ProjectOutsourcingAllocationService allocationService =
            new ProjectOutsourcingAllocationServiceImpl();

    @Test
    void testAllocateVirtualOutflow_fifoAcrossTwoIssuesUsesOldestRemainingQuantityFirst() {
        List<IssueLot> candidates = Arrays.asList(
                issueLot(102L, 1002L, "2026-07-02T09:00:00", "6.0000", "0.0000", "5.00"),
                issueLot(101L, 1001L, "2026-07-01T09:00:00", "5.0000", "0.0000", "4.00"));

        List<VirtualOutflowAllocation> allocations = allocationService.allocateVirtualOutflow(
                money("8.0000"), candidates);

        assertEquals(2, allocations.size());
        assertOutflow(allocations.get(0), 101L, 1001L, "5.0000", "4.00", "20.00");
        assertOutflow(allocations.get(1), 102L, 1002L, "3.0000", "5.00", "15.00");
    }

    @Test
    void testAllocateVirtualOutflow_sameConfirmationTimeUsesStockLedgerIdAsStableFifoTieBreaker() {
        List<IssueLot> candidates = Arrays.asList(
                issueLot(101L, 1002L, "2026-07-01T09:00:00", "5.0000", "0.0000", "5.00"),
                issueLot(102L, 1001L, "2026-07-01T09:00:00", "5.0000", "0.0000", "4.00"));

        List<VirtualOutflowAllocation> allocations = allocationService.allocateVirtualOutflow(
                money("6.0000"), candidates);

        assertEquals(2, allocations.size());
        assertOutflow(allocations.get(0), 102L, 1001L, "5.0000", "4.00", "20.00");
        assertOutflow(allocations.get(1), 101L, 1002L, "1.0000", "5.00", "5.00");
    }

    @Test
    void testAllocateVirtualOutflow_subtractsPriorAllocationsAndRejectsOverAllocation() {
        List<IssueLot> candidates = Arrays.asList(
                issueLot(101L, 1001L, "2026-07-01T09:00:00", "5.0000", "4.0000", "4.00"),
                issueLot(102L, 1002L, "2026-07-02T09:00:00", "2.0000", "0.0000", "5.00"));

        List<VirtualOutflowAllocation> allocations = allocationService.allocateVirtualOutflow(
                money("3.0000"), candidates);

        assertOutflow(allocations.get(0), 101L, 1001L, "1.0000", "4.00", "4.00");
        assertOutflow(allocations.get(1), 102L, 1002L, "2.0000", "5.00", "10.00");
        assertServiceException(() -> allocationService.allocateVirtualOutflow(money("3.0001"), candidates),
                OUTSOURCING_QUANTITY_EXCEEDED);
    }

    @Test
    void testAllocateVirtualOutflow_usesCumulativeSourceAmountAcrossReceipts() {
        IssueLot lot = new IssueLot(101L, 1001L, LocalDateTime.parse("2026-07-01T09:00:00"),
                money("1.0000"), money("0.5000"), money("0.01"), money("0.01"));

        List<VirtualOutflowAllocation> allocations = allocationService.allocateVirtualOutflow(
                money("0.5000"), Collections.singletonList(lot));

        assertEquals(1, allocations.size());
        assertOutflow(allocations.get(0), 101L, 1001L, "0.5000", "0.01", "0.00");
        assertMoney("0.01", lot.getAllocatedAmount().add(allocations.get(0).getAmount()));
    }

    @Test
    void testAllocateVirtualOutflow_rejectsInconsistentPriorCumulativeAmount() {
        IssueLot lot = new IssueLot(101L, 1001L, LocalDateTime.parse("2026-07-01T09:00:00"),
                money("2.0000"), money("1.0000"), money("0.00"), money("10.00"));

        assertServiceException(() -> allocationService.allocateVirtualOutflow(
                        money("1.0000"), Collections.singletonList(lot)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateVirtualOutflow_rejectsQuantityScaleAndPrecisionOutsideDecimal18_4() {
        List<IssueLot> candidates = Collections.singletonList(
                issueLot(101L, 1001L, "2026-07-01T09:00:00", "5.0000", "0.0000", "4.00"));

        assertServiceException(() -> allocationService.allocateVirtualOutflow(money("0.00001"), candidates),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
        assertServiceException(() -> allocationService.allocateVirtualOutflow(money("1.0000"),
                        Collections.singletonList(issueLot(101L, 1001L, "2026-07-01T09:00:00",
                                "100000000000000.0000", "0.0000", "4.00"))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateVirtualOutflow_acceptsLosslessTrailingZerosAndScientificNotation() {
        List<IssueLot> candidates = Collections.singletonList(
                issueLot(101L, 1001L, "2026-07-01T09:00:00", "1E+1", "0E+100", "1.2300E+2"));

        List<VirtualOutflowAllocation> allocations = allocationService.allocateVirtualOutflow(
                money("1.00000"), candidates);

        assertEquals(1, allocations.size());
        assertOutflow(allocations.get(0), 101L, 1001L, "1.0000", "123.00", "123.00");
    }

    @Test
    void testAllocateVirtualOutflow_rejectsDerivedAmountOverflow() {
        List<IssueLot> candidates = Collections.singletonList(
                issueLot(101L, 1001L, "2026-07-01T09:00:00", "2.0000", "0.0000",
                        "9999999999999999.99"));

        assertServiceException(() -> allocationService.allocateVirtualOutflow(money("2.0000"), candidates),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testCalculateServiceAmounts_partialReceiptsUseCumulativeGrossNetTaxDeltas() {
        ServiceLineFacts released = new ServiceLineFacts(money("3.0000"), money("100.00"), money("13.0000"));

        ServiceAmounts first = allocationService.calculateServiceAmounts(released,
                cumulative("0.0000", "0.00", "0.00", "0.00"), money("1.0000"));
        ServiceAmounts second = allocationService.calculateServiceAmounts(released,
                cumulative("1.0000", "33.33", "29.50", "3.83"), money("1.0000"));
        ServiceAmounts last = allocationService.calculateServiceAmounts(released,
                cumulative("2.0000", "66.67", "59.00", "7.67"), money("1.0000"));

        assertServiceAmounts(first, "33.33", "29.50", "3.83");
        assertServiceAmounts(second, "33.34", "29.50", "3.84");
        assertServiceAmounts(last, "33.33", "29.50", "3.83");
        assertMoney("100.00", first.getGrossAmount().add(second.getGrossAmount()).add(last.getGrossAmount()));
        assertMoney("88.50", first.getNetAmount().add(second.getNetAmount()).add(last.getNetAmount()));
        assertMoney("11.50", first.getTaxAmount().add(second.getTaxAmount()).add(last.getTaxAmount()));
    }

    @Test
    void testCalculateServiceAmounts_allowsSignedTaxRoundingCorrectionWithNonNegativeCumulativeTax() {
        ServiceLineFacts released = new ServiceLineFacts(money("3.0000"), money("0.03"), money("50.0000"));

        ServiceAmounts first = allocationService.calculateServiceAmounts(released,
                cumulative("0.0000", "0.00", "0.00", "0.00"), money("0.6000"));
        ServiceAmounts correction = allocationService.calculateServiceAmounts(released,
                cumulative("0.6000", "0.01", "0.00", "0.01"), money("0.3000"));

        assertServiceAmounts(first, "0.01", "0.00", "0.01");
        assertServiceAmounts(correction, "0.00", "0.01", "-0.01");
        assertMoney("0.00", first.getTaxAmount().add(correction.getTaxAmount()));
        assertMoney("0.00", correction.getGrossAmount().subtract(
                correction.getNetAmount().add(correction.getTaxAmount())));
    }

    @Test
    void testCalculateServiceAmounts_rejectsMoneyScaleAndPrecisionOutsideDecimal18_2() {
        CumulativeServiceFacts empty = cumulative("0.0000", "0.00", "0.00", "0.00");

        assertServiceException(() -> allocationService.calculateServiceAmounts(
                        new ServiceLineFacts(money("1.0000"), money("100.001"), money("13.0000")),
                        empty, money("1.0000")),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
        assertServiceException(() -> allocationService.calculateServiceAmounts(
                        new ServiceLineFacts(money("1.0000"), money("10000000000000000.00"), money("13.0000")),
                        empty, money("1.0000")),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateOutputCosts_singleOutputFreezesInputCostServiceNetAndHalfUpUnitCost() {
        ConsumptionAllocation consumption = consumption(7001L, "2.0000", "31.00", "62.00");
        OutputDeclaration output = output(9001L, "2.0000", 7001L);

        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                Collections.singletonList(consumption), Collections.singletonList(output),
                serviceByOutput(9001L, service("20.34", "18.00", "2.34")));

        assertEquals(1, allocations.size());
        OutputCostAllocation allocation = allocations.get(0);
        assertMoney("62.00", allocation.getAllocatedInputCost());
        assertMoney("18.00", allocation.getServiceNetAmount());
        assertMoney("40.00", allocation.getOutputUnitCost());
    }

    @Test
    void testBuildOutputCostPersistenceRows_usesHighestConsumptionAsOnlyMoneyCarrier() {
        List<ConsumptionAllocation> consumptions = Arrays.asList(
                consumption(7003L, "0.5000", "30.00", "15.00"),
                consumption(7001L, "0.5000", "20.00", "10.00"),
                consumption(7002L, "1.0000", "20.00", "20.00"));
        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                consumptions, Collections.singletonList(output(9001L, "3.0000", 7002L, 7003L, 7001L)),
                serviceByOutput(9001L, service("16.96", "15.01", "1.95")));
        Map<Long, BigDecimal> roundingByOutput = new LinkedHashMap<>();
        roundingByOutput.put(9001L, money("0.01"));

        List<OutputCostPersistenceRow> rows = allocationService.buildOutputCostPersistenceRows(
                allocations, roundingByOutput);

        assertEquals(3, rows.size());
        assertPersistenceRow(rows.get(0), 9001L, 7001L, "0.5000", "10.00",
                "0.00", "0.00", "0.00", "20.00", "0.00");
        assertPersistenceRow(rows.get(1), 9001L, 7002L, "1.0000", "20.00",
                "0.00", "0.00", "0.00", "20.00", "0.00");
        assertPersistenceRow(rows.get(2), 9001L, 7003L, "0.5000", "15.00",
                "16.96", "15.01", "1.95", "20.00", "0.01");
        rows.forEach(row -> assertMoney("3.0000", row.getOutputQuantity()));
    }

    @Test
    void testBuildOutputCostPersistenceRows_allowsOneSourceAllocationAcrossTwoOutputsAndConservesFacts() {
        List<ConsumptionAllocation> segments = Arrays.asList(
                new ConsumptionAllocation(1L, 7001L, money("0.5000"), money("0.01"),
                        money("0.01"), money("1.0000"), money("0.01")),
                new ConsumptionAllocation(2L, 7001L, money("0.5000"), money("0.01"),
                        money("0.00"), money("1.0000"), money("0.01")));
        List<OutputDeclaration> outputs = Arrays.asList(
                output(9001L, "1.0000", 1L),
                output(9002L, "1.0000", 2L));
        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                segments, outputs, zeroServiceByOutput(9001L, 9002L));
        Map<Long, BigDecimal> roundingByOutput = new LinkedHashMap<>();
        roundingByOutput.put(9001L, money("0.00"));
        roundingByOutput.put(9002L, money("0.00"));

        List<OutputCostPersistenceRow> rows = allocationService.buildOutputCostPersistenceRows(
                allocations, roundingByOutput);

        assertEquals(2, rows.size());
        assertPersistenceRow(rows.get(0), 9001L, 7001L, "0.5000", "0.01",
                "0.00", "0.00", "0.00", "0.01", "0.00");
        assertPersistenceRow(rows.get(1), 9002L, 7001L, "0.5000", "0.00",
                "0.00", "0.00", "0.00", "0.00", "0.00");
        assertMoney("1.0000", rows.stream().map(OutputCostPersistenceRow::getAllocatedInputQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("0.01", rows.stream().map(OutputCostPersistenceRow::getAllocatedInputCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void testAllocateOutputCosts_rejectsIncompleteSegmentsForSourceAllocation() {
        ConsumptionAllocation incomplete = new ConsumptionAllocation(
                1L, 7001L, money("0.5000"), money("10.00"), money("5.00"),
                money("1.0000"), money("10.00"));

        assertServiceException(() -> allocationService.allocateOutputCosts(
                        Collections.singletonList(incomplete),
                        Collections.singletonList(output(9001L, "1.0000", 1L)),
                        zeroServiceByOutput(9001L)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testBuildOutputCostPersistenceRows_rejectsNullAllocationBeforeSorting() {
        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                Collections.singletonList(consumption(7001L, "1.0000", "10.00", "10.00")),
                Collections.singletonList(output(9001L, "1.0000", 7001L)), zeroServiceByOutput(9001L));
        Map<Long, BigDecimal> roundingByOutput = new LinkedHashMap<>();
        roundingByOutput.put(9001L, money("0.00"));

        assertServiceException(() -> allocationService.buildOutputCostPersistenceRows(
                        Arrays.asList(allocations.get(0), null), roundingByOutput),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testBuildOutputCostPersistenceRows_rejectsRemainderOnNonTailOutput() {
        List<ConsumptionAllocation> consumptions = Arrays.asList(
                consumption(7001L, "1.0000", "10.00", "10.00"),
                consumption(7002L, "1.0000", "10.00", "10.00"));
        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(consumptions,
                Arrays.asList(output(9001L, "3.0000", 7001L), output(9009L, "3.0000", 7002L)),
                zeroServiceByOutput(9001L, 9009L));
        Map<Long, BigDecimal> wrongCarrier = new LinkedHashMap<>();
        wrongCarrier.put(9001L, money("0.02"));
        wrongCarrier.put(9009L, money("0.00"));

        assertServiceException(() -> allocationService.buildOutputCostPersistenceRows(allocations, wrongCarrier),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateOutputCosts_multipleOutputsRequireCompleteNonOverlappingExplicitMappings() {
        List<ConsumptionAllocation> consumptions = Arrays.asList(
                consumption(7001L, "1.0000", "10.00", "10.00"),
                consumption(7002L, "2.0000", "10.00", "20.00"));
        List<OutputDeclaration> completeMappings = Arrays.asList(
                output(9001L, "1.0000", 7001L),
                output(9002L, "2.0000", 7002L));

        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                consumptions, completeMappings, zeroServiceByOutput(9001L, 9002L));

        assertEquals(2, allocations.size());
        assertMoney("10.00", allocations.get(0).getAllocatedInputCost());
        assertMoney("20.00", allocations.get(1).getAllocatedInputCost());
        assertServiceException(() -> allocationService.allocateOutputCosts(consumptions,
                        Collections.singletonList(output(9001L, "1.0000", 7001L)),
                        zeroServiceByOutput(9001L)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
        assertServiceException(() -> allocationService.allocateOutputCosts(consumptions,
                        Arrays.asList(output(9001L, "1.0000", 7001L, 7002L),
                                output(9002L, "2.0000", 7002L)),
                        zeroServiceByOutput(9001L, 9002L)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateOutputCosts_acceptsCumulativeRoundingAndRejectsLargerAmountDrift() {
        OutputDeclaration output = output(9001L, "2.0000", 7001L);

        assertServiceException(() -> allocationService.allocateOutputCosts(
                        Collections.singletonList(consumption(7001L, "2.0000", "3.001", "6.00")),
                        Collections.singletonList(output), zeroServiceByOutput(9001L)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
        List<OutputCostAllocation> rounded = allocationService.allocateOutputCosts(
                Collections.singletonList(consumption(7001L, "2.0000", "3.00", "5.99")),
                Collections.singletonList(output), zeroServiceByOutput(9001L));
        assertMoney("5.99", rounded.get(0).getAllocatedInputCost());
        assertServiceException(() -> allocationService.allocateOutputCosts(
                        Collections.singletonList(consumption(7001L, "2.0000", "3.00", "5.98")),
                        Collections.singletonList(output), zeroServiceByOutput(9001L)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateOutputCosts_acceptsHalfUpAndAdjacentCumulativeRoundingAmounts() {
        OutputDeclaration output = output(9001L, "1.0050", 7001L);

        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                Collections.singletonList(consumption(7001L, "1.0050", "1.00", "1.01")),
                Collections.singletonList(output), zeroServiceByOutput(9001L));

        assertMoney("1.01", allocations.get(0).getAllocatedInputCost());
        List<OutputCostAllocation> cumulativeRounded = allocationService.allocateOutputCosts(
                Collections.singletonList(consumption(7001L, "1.0050", "1.00", "1.00")),
                Collections.singletonList(output), zeroServiceByOutput(9001L));
        assertMoney("1.00", cumulativeRounded.get(0).getAllocatedInputCost());
    }

    @Test
    void testAllocateOutputCosts_rejectsDerivedUnitCostOverflow() {
        OutputDeclaration output = output(9001L, "1.0000", 7001L);

        assertServiceException(() -> allocationService.allocateOutputCosts(
                        Collections.singletonList(consumption(7001L, "1.0000",
                                "9999999999999999.99", "9999999999999999.99")),
                        Collections.singletonList(output),
                        serviceByOutput(9001L, service("9999999999999999.99",
                                "9999999999999999.99", "0.00"))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateOutputCosts_preservesInputAndServiceCostAcrossOutputs() {
        List<ConsumptionAllocation> consumptions = Arrays.asList(
                consumption(7001L, "1.0000", "10.00", "10.00"),
                consumption(7002L, "2.0000", "10.00", "20.00"));
        List<OutputDeclaration> outputs = Arrays.asList(
                output(9001L, "1.0000", 7001L),
                output(9002L, "2.0000", 7002L));
        Map<Long, ServiceAmounts> serviceAmounts = new LinkedHashMap<>();
        serviceAmounts.put(9001L, service("5.65", "5.00", "0.65"));
        serviceAmounts.put(9002L, service("7.91", "7.00", "0.91"));

        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                consumptions, outputs, serviceAmounts);

        assertEquals(2, allocations.size());
        assertMoney("10.00", allocations.get(0).getAllocatedInputCost());
        assertMoney("5.00", allocations.get(0).getServiceNetAmount());
        assertMoney("15.00", allocations.get(0).getOutputUnitCost());
        assertMoney("20.00", allocations.get(1).getAllocatedInputCost());
        assertMoney("7.00", allocations.get(1).getServiceNetAmount());
        assertMoney("13.50", allocations.get(1).getOutputUnitCost());

        BigDecimal allocatedInputCost = allocations.stream()
                .map(OutputCostAllocation::getAllocatedInputCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal allocatedServiceNet = allocations.stream()
                .map(OutputCostAllocation::getServiceNetAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal outputInventoryAmount = allocations.get(0).getOutputUnitCost().multiply(money("1.0000"))
                .add(allocations.get(1).getOutputUnitCost().multiply(money("2.0000")));
        assertMoney("30.00", allocatedInputCost);
        assertMoney("12.00", allocatedServiceNet);
        assertMoney("42.00", outputInventoryAmount);
        assertMoney("42.00", allocatedInputCost.add(allocatedServiceNet));
    }

    @Test
    void testOutputUnitCost_nonDivisibleAmountsRemainConservedAfterHighestIdRoundingAdjustment() {
        List<ConsumptionAllocation> consumptions = Arrays.asList(
                consumption(7001L, "1.0000", "10.00", "10.00"),
                consumption(7002L, "1.0000", "10.00", "10.00"));
        List<OutputDeclaration> outputs = Arrays.asList(
                output(9009L, "3.0000", 7002L),
                output(9001L, "3.0000", 7001L));

        List<OutputCostAllocation> allocations = allocationService.allocateOutputCosts(
                consumptions, outputs, zeroServiceByOutput(9001L, 9009L));
        List<RoundedOutputAmount> roundedAmounts = Arrays.asList(
                roundedOutputAmount(allocations.get(0)), roundedOutputAmount(allocations.get(1)));
        Map<Long, BigDecimal> adjustments = allocationService.allocateRoundingAdjustment(
                money("20.00"), roundedAmounts);

        assertMoney("3.33", allocations.get(0).getOutputUnitCost());
        assertMoney("3.33", allocations.get(1).getOutputUnitCost());
        assertMoney("0.00", adjustments.get(9001L));
        assertMoney("0.02", adjustments.get(9009L));
        assertMoney("20.00", adjustedTotal(roundedAmounts, adjustments));
    }

    @Test
    void testAllocateRoundingAdjustment_assignsOnlyToHighestOutputReceiptItemId() {
        List<RoundedOutputAmount> roundedAmounts = Arrays.asList(
                new RoundedOutputAmount(9009L, money("19.99")),
                new RoundedOutputAmount(9001L, money("10.00")));

        Map<Long, BigDecimal> adjustments = allocationService.allocateRoundingAdjustment(
                money("30.00"), roundedAmounts);

        assertEquals(2, adjustments.size());
        assertMoney("0.00", adjustments.get(9001L));
        assertMoney("0.01", adjustments.get(9009L));
        assertMoney("30.00", adjustedTotal(roundedAmounts, adjustments));
    }

    @Test
    void testAllocateRoundingAdjustment_negativeRemainderStillUsesHighestOutputReceiptItemId() {
        List<RoundedOutputAmount> roundedAmounts = Arrays.asList(
                new RoundedOutputAmount(9009L, money("20.01")),
                new RoundedOutputAmount(9001L, money("10.00")));

        Map<Long, BigDecimal> adjustments = allocationService.allocateRoundingAdjustment(
                money("30.00"), roundedAmounts);

        assertEquals(2, adjustments.size());
        assertMoney("0.00", adjustments.get(9001L));
        assertMoney("-0.01", adjustments.get(9009L));
        assertMoney("30.00", adjustedTotal(roundedAmounts, adjustments));
    }

    @Test
    void testAllocateRoundingAdjustment_rejectsNullOutputBeforeSorting() {
        assertServiceException(() -> allocationService.allocateRoundingAdjustment(money("10.00"),
                        Arrays.asList(new RoundedOutputAmount(9001L, money("10.00")), null)),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateRoundingAdjustment_rejectsNegativeTargetAndOutputAmounts() {
        assertServiceException(() -> allocationService.allocateRoundingAdjustment(money("-1.00"),
                        Collections.singletonList(new RoundedOutputAmount(9001L, money("0.00")))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
        assertServiceException(() -> allocationService.allocateRoundingAdjustment(money("0.00"),
                        Collections.singletonList(new RoundedOutputAmount(9001L, money("-1.00")))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testAllocateRoundingAdjustment_distributesNegativeRemainderAcrossOutputsWithoutNegativeRows() {
        List<RoundedOutputAmount> roundedAmounts = Arrays.asList(
                new RoundedOutputAmount(9001L, money("10.00")),
                new RoundedOutputAmount(9009L, money("1.00")));

        Map<Long, BigDecimal> adjustments = allocationService.allocateRoundingAdjustment(
                money("5.00"), roundedAmounts);

        assertMoney("-5.00", adjustments.get(9001L));
        assertMoney("-1.00", adjustments.get(9009L));
        assertTrue(money("10.00").add(adjustments.get(9001L)).signum() >= 0);
        assertTrue(money("1.00").add(adjustments.get(9009L)).signum() >= 0);
        assertMoney("5.00", adjustedTotal(roundedAmounts, adjustments));
    }

    @Test
    void testBuildReversalAllocations_usesOnlyFrozenFactsInReverseConfirmationOrder() {
        List<FrozenOutflowAllocation> frozen = Arrays.asList(
                frozen(8101L, 101L, 1001L, "5.0000", "4.00", "20.00"),
                frozen(8102L, 102L, 1002L, "3.0000", "5.00", "15.00"));

        List<ReversalAllocation> reversals = allocationService.buildReversalAllocations(frozen);

        assertEquals(2, reversals.size());
        assertReversal(reversals.get(0), 8102L, 102L, 1002L, "3.0000", "5.00", "15.00");
        assertReversal(reversals.get(1), 8101L, 101L, 1001L, "5.0000", "4.00", "20.00");
    }

    @Test
    void testBuildReversalAllocations_sortsByFrozenAllocationIdDescendingRegardlessOfInputOrder() {
        List<FrozenOutflowAllocation> frozen = Arrays.asList(
                frozen(8102L, 102L, 1002L, "3.0000", "5.00", "15.00"),
                frozen(8101L, 101L, 1001L, "5.0000", "4.00", "20.00"),
                frozen(8103L, 103L, 1003L, "2.0000", "6.00", "12.00"));

        List<ReversalAllocation> reversals = allocationService.buildReversalAllocations(frozen);

        assertEquals(8103L, reversals.get(0).getSourceAllocationId());
        assertEquals(8102L, reversals.get(1).getSourceAllocationId());
        assertEquals(8101L, reversals.get(2).getSourceAllocationId());
    }

    @Test
    void testBuildReversalAllocations_acceptsCumulativeRoundingAndRejectsLargerAmountDrift() {
        assertServiceException(() -> allocationService.buildReversalAllocations(Collections.singletonList(
                        frozen(8101L, 101L, 1001L, "1.00001", "4.00", "4.00"))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
        List<ReversalAllocation> rounded = allocationService.buildReversalAllocations(Collections.singletonList(
                frozen(8101L, 101L, 1001L, "2.0000", "4.00", "7.99")));
        assertReversal(rounded.get(0), 8101L, 101L, 1001L, "2.0000", "4.00", "7.99");
        List<ReversalAllocation> zeroTail = allocationService.buildReversalAllocations(Collections.singletonList(
                frozen(8102L, 102L, 1002L, "0.5000", "0.01", "0.00")));
        assertReversal(zeroTail.get(0), 8102L, 102L, 1002L, "0.5000", "0.01", "0.00");
        assertServiceException(() -> allocationService.buildReversalAllocations(Collections.singletonList(
                        frozen(8101L, 101L, 1001L, "2.0000", "4.00", "7.98"))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    private static IssueLot issueLot(Long issueItemId, Long stockLedgerId, String confirmedTime,
                                     String issuedQuantity, String allocatedQuantity, String unitCost) {
        return new IssueLot(issueItemId, stockLedgerId, LocalDateTime.parse(confirmedTime),
                money(issuedQuantity), money(allocatedQuantity), money(unitCost));
    }

    private static ConsumptionAllocation consumption(Long id, String quantity, String unitCost, String amount) {
        return new ConsumptionAllocation(id, money(quantity), money(unitCost), money(amount));
    }

    private static OutputDeclaration output(Long outputReceiptItemId, String outputQuantity,
                                            Long... consumptionAllocationIds) {
        return new OutputDeclaration(outputReceiptItemId, money(outputQuantity),
                Arrays.asList(consumptionAllocationIds));
    }

    private static CumulativeServiceFacts cumulative(String quantity, String gross, String net, String tax) {
        return new CumulativeServiceFacts(money(quantity), money(gross), money(net), money(tax));
    }

    private static ServiceAmounts service(String gross, String net, String tax) {
        return new ServiceAmounts(money(gross), money(net), money(tax));
    }

    private static Map<Long, ServiceAmounts> serviceByOutput(Long outputReceiptItemId, ServiceAmounts amounts) {
        Map<Long, ServiceAmounts> result = new LinkedHashMap<>();
        result.put(outputReceiptItemId, amounts);
        return result;
    }

    private static Map<Long, ServiceAmounts> zeroServiceByOutput(Long... outputReceiptItemIds) {
        Map<Long, ServiceAmounts> result = new LinkedHashMap<>();
        for (Long outputReceiptItemId : outputReceiptItemIds) {
            result.put(outputReceiptItemId, service("0.00", "0.00", "0.00"));
        }
        return result;
    }

    private static FrozenOutflowAllocation frozen(Long id, Long issueItemId, Long sourceStockLedgerId,
                                                   String quantity, String unitCost, String amount) {
        return new FrozenOutflowAllocation(id, issueItemId, sourceStockLedgerId,
                money(quantity), money(unitCost), money(amount));
    }

    private static RoundedOutputAmount roundedOutputAmount(OutputCostAllocation allocation) {
        return new RoundedOutputAmount(allocation.getOutputReceiptItemId(), allocation.getOutputUnitCost()
                .multiply(allocation.getOutputQuantity()).setScale(2, RoundingMode.HALF_UP));
    }

    private static void assertOutflow(VirtualOutflowAllocation actual, Long issueItemId, Long stockLedgerId,
                                      String quantity, String unitCost, String amount) {
        assertEquals(issueItemId, actual.getSourceIssueItemId());
        assertEquals(stockLedgerId, actual.getSourceStockLedgerId());
        assertMoney(quantity, actual.getQuantity());
        assertMoney(unitCost, actual.getUnitCost());
        assertMoney(amount, actual.getAmount());
    }

    private static void assertServiceAmounts(ServiceAmounts actual, String gross, String net, String tax) {
        assertMoney(gross, actual.getGrossAmount());
        assertMoney(net, actual.getNetAmount());
        assertMoney(tax, actual.getTaxAmount());
    }

    private static void assertReversal(ReversalAllocation actual, Long sourceAllocationId, Long issueItemId,
                                       Long stockLedgerId, String quantity, String unitCost, String amount) {
        assertEquals(sourceAllocationId, actual.getSourceAllocationId());
        assertEquals(issueItemId, actual.getSourceIssueItemId());
        assertEquals(stockLedgerId, actual.getSourceStockLedgerId());
        assertMoney(quantity, actual.getQuantity());
        assertMoney(unitCost, actual.getUnitCost());
        assertMoney(amount, actual.getAmount());
    }

    private static void assertPersistenceRow(OutputCostPersistenceRow actual, Long outputReceiptItemId,
                                             Long consumptionAllocationId, String inputQuantity, String inputCost,
                                             String serviceGross, String serviceNet, String serviceTax,
                                             String outputUnitCost, String roundingRemainder) {
        assertEquals(outputReceiptItemId, actual.getOutputReceiptItemId());
        assertEquals(consumptionAllocationId, actual.getConsumptionAllocationId());
        assertMoney(inputQuantity, actual.getAllocatedInputQuantity());
        assertMoney(inputCost, actual.getAllocatedInputCost());
        assertMoney(serviceGross, actual.getServiceGrossAmount());
        assertMoney(serviceNet, actual.getServiceNetAmount());
        assertMoney(serviceTax, actual.getServiceTaxAmount());
        assertMoney(outputUnitCost, actual.getOutputUnitCost());
        assertMoney(roundingRemainder, actual.getRoundingRemainder());
    }

    private static BigDecimal adjustedTotal(List<RoundedOutputAmount> roundedAmounts,
                                            Map<Long, BigDecimal> adjustments) {
        return roundedAmounts.stream()
                .map(amount -> amount.getRoundedAmount().add(adjustments.get(amount.getOutputReceiptItemId())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, money(expected).compareTo(actual));
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

}
