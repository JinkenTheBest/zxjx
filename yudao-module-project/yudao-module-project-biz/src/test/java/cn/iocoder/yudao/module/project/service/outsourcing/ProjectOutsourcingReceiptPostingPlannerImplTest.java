package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_EXCEEDED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_NOT_BALANCED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

class ProjectOutsourcingReceiptPostingPlannerImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectOutsourcingReceiptPostingPlannerImpl planner;
    @Mock
    private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Mock
    private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Mock
    private ProjectOutsourcingOutputCostAllocationMapper outputCostAllocationMapper;
    @Spy
    private ProjectOutsourcingAllocationService allocationService = new ProjectOutsourcingAllocationServiceImpl();
    @Spy
    private ProjectOutsourcingReceiptCostPolicy receiptCostPolicy =
            new ProjectOutsourcingReceiptCostPolicy(new ProjectOutsourcingAllocationServiceImpl());

    @BeforeEach
    void mockNoPriorConfirmedAllocations() {
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                anyCollection())).thenReturn(Collections.emptyMap());
    }

    @Test
    void testPrepareAndBuildOutputCostRows_usesFifoExplicitMappingAndCumulativeServiceDelta() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Collections.singletonList(issueLot()));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Collections.singletonList(601L))).thenReturn(Collections.emptyMap());
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Collections.singletonList(301L))).thenReturn(Collections.emptyList());

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), receiptItems(), orderItems(), Collections.singletonList(mapping("2.0000")));

        assertEquals(1, prepared.getVirtualAllocations().size());
        ProjectOutsourcingVirtualOutflowAllocationDO allocation = prepared.getVirtualAllocations().get(0);
        assertEquals("OUTSOURCING_RECEIPT", allocation.getOutflowType());
        assertEquals(102L, allocation.getOutflowItemId());
        assertEquals(601L, allocation.getSourceIssueItemId());
        assertEquals(new BigDecimal("62.00"), allocation.getAmount());
        assertEquals(2, prepared.getStockMutations().size());
        assertMutation(prepared.getStockMutations().get(0), "OUT", "outsourcing:600", "31.00", "62.00");
        assertMutation(prepared.getStockMutations().get(1), "IN", "WH-FINISHED", "40.09", "80.18");

        allocation.setId(711L);
        List<ProjectOutsourcingOutputCostAllocationDO> rows = planner.buildOutputCostRows(
                prepared, Collections.singletonList(allocation));

        assertEquals(1, rows.size());
        ProjectOutsourcingOutputCostAllocationDO row = rows.get(0);
        assertEquals(101L, row.getOutputReceiptItemId());
        assertEquals(711L, row.getConsumptionAllocationId());
        assertEquals(new BigDecimal("20.00"), row.getServiceGrossAmount());
        assertEquals(new BigDecimal("18.18"), row.getServiceNetAmount());
        assertEquals(new BigDecimal("1.82"), row.getServiceTaxAmount());
        assertEquals(new BigDecimal("40.09"), row.getOutputUnitCost());
        assertEquals(new BigDecimal("0.00"), row.getRoundingRemainder());
    }

    @Test
    void testPrepare_rejectsIncompleteExplicitMappingBeforeStockPosting() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Collections.singletonList(issueLot()));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Collections.singletonList(601L))).thenReturn(Collections.emptyMap());

        assertServiceException(() -> planner.prepare(
                order(), receiptItems(), orderItems(), Collections.singletonList(mapping("1.0000"))),
                OUTSOURCING_QUANTITY_NOT_BALANCED);
    }

    @Test
    void testPrepare_usesPriorConfirmedSourceAmountForFinalLotRemainder() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Collections.singletonList(
                issueLot(601L, "1.0000", "0.01", 6011L)));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Collections.singletonList(601L))).thenReturn(Collections.singletonMap(
                601L, new ConfirmedAllocationTotals(
                        new BigDecimal("0.5000"), new BigDecimal("0.01"))));
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Collections.singletonList(301L))).thenReturn(Collections.emptyList());
        List<ProjectOutsourcingReceiptItemDO> items = Arrays.asList(
                outputItem(101L, "0.5000"),
                virtualOutflow(102L, 302L, "0.5000", "INPUT_CONSUMPTION"));

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), items, cumulativeOrderItems("0.5000", "0.0000"),
                Collections.singletonList(mapping(101L, 601L, "0.5000")));

        assertEquals(1, prepared.getVirtualAllocations().size());
        assertAllocation(prepared.getVirtualAllocations().get(0), 102L, 601L, "0.5000", "0.00");
    }

    @Test
    void testPrepare_advancesCurrentReceiptAllocationAcrossVirtualOutflows() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Arrays.asList(
                issueLot(601L, "5.0000", "10.00", 6011L),
                issueLot(602L, "5.0000", "20.00", 6021L)));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Arrays.asList(601L, 602L))).thenReturn(Collections.emptyMap());

        List<ProjectOutsourcingReceiptItemDO> items = Arrays.asList(
                virtualOutflow(101L, 302L, "4.0000", "UNUSED_INPUT_RETURN"),
                virtualOutflow(102L, 302L, "4.0000", "UNUSED_INPUT_RETURN"));
        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), items, Collections.singletonList(inputOrderItem()), Collections.emptyList());

        assertEquals(3, prepared.getVirtualAllocations().size());
        assertAllocation(prepared.getVirtualAllocations().get(0), 101L, 601L, "4.0000", "40.00");
        assertAllocation(prepared.getVirtualAllocations().get(1), 102L, 601L, "1.0000", "10.00");
        assertAllocation(prepared.getVirtualAllocations().get(2), 102L, 602L, "3.0000", "60.00");
    }

    @Test
    void testPrepare_repairedReturnUsesPairedInputForFifo() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Collections.singletonList(issueLot()));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Collections.singletonList(601L))).thenReturn(Collections.emptyMap());

        ProjectOutsourcingOrderItemDO repairedOutput = ProjectOutsourcingOrderItemDO.builder().id(301L)
                .orderId(200L).itemRole("OUTPUT").returnOfItemId(302L).materialId(501L)
                .unitSnapshot("pcs").plannedQuantity(new BigDecimal("1.0000"))
                .cancelledQuantity(BigDecimal.ZERO).settlementBasis("REPAIRED_RETURN")
                .settlementQuantity(new BigDecimal("1.0000")).taxIncludedUnitPrice(new BigDecimal("10.00"))
                .taxRate(new BigDecimal("10.0000")).build();
        ProjectOutsourcingReceiptItemDO repairedReturn = ProjectOutsourcingReceiptItemDO.builder().id(101L)
                .receiptId(100L).orderItemId(301L).itemType("REPAIRED_RETURN").materialId(502L)
                .unitSnapshot("kg").quantity(new BigDecimal("1.0000"))
                .sourceWarehouseCode("outsourcing:600").sourceWarehouseName("Vendor A")
                .targetWarehouseCode("WH-FINISHED").targetWarehouseName("Finished warehouse").build();

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), Collections.singletonList(repairedReturn),
                Arrays.asList(repairedOutput, inputOrderItem()), Collections.emptyList());

        assertEquals(301L, repairedReturn.getOrderItemId());
        assertEquals(1, prepared.getVirtualAllocations().size());
        assertAllocation(prepared.getVirtualAllocations().get(0), 101L, 601L, "1.0000", "31.00");
    }

    @Test
    void testPrepare_multipleOutputsUseRunningCumulativeServiceFactsById() {
        mockTwoOutputLots();
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Arrays.asList(301L, 301L))).thenReturn(Collections.singletonList(
                ProjectOutsourcingReceiptServiceFactDO.builder().orderItemId(301L)
                        .receiptQuantity(new BigDecimal("1.0000")).grossAmount(new BigDecimal("0.01"))
                        .netAmount(new BigDecimal("0.01")).taxAmount(new BigDecimal("0.00")).build()));

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), twoOutputs(), cumulativeOrderItems("4.0000"),
                Arrays.asList(mapping(101L, 601L, "1.0000"), mapping(103L, 602L, "1.0000")));

        assertServiceAmounts(prepared.getServiceAmountsByOutput().get(101L), "0.01", "0.01", "0.00");
        assertServiceAmounts(prepared.getServiceAmountsByOutput().get(103L), "0.01", "0.00", "0.01");
    }

    @Test
    void testPrepareAndBuildOutputCostRows_splitsOneIssueLotAllocationAcrossOutputsByMappingQuantity() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Collections.singletonList(
                issueLot(601L, "2.0000", "0.01", 6011L)));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Collections.singletonList(601L))).thenReturn(Collections.emptyMap());
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Arrays.asList(301L, 301L))).thenReturn(Collections.emptyList());

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), twoOutputs(), cumulativeOrderItems("2.0000", "0.0000"),
                Arrays.asList(mapping(101L, 601L, "0.5000"), mapping(103L, 601L, "1.5000")));

        assertEquals(2, prepared.getVirtualAllocations().size());
        prepared.getVirtualAllocations().get(0).setId(711L);
        prepared.getVirtualAllocations().get(1).setId(712L);

        List<ProjectOutsourcingOutputCostAllocationDO> rows = planner.buildOutputCostRows(
                prepared, prepared.getVirtualAllocations());

        assertEquals(3, rows.size());
        assertCostSegment(rows.get(0), 101L, 711L, "0.5000", "0.01");
        assertCostSegment(rows.get(1), 103L, 711L, "0.5000", "0.00");
        assertCostSegment(rows.get(2), 103L, 712L, "1.0000", "0.01");
        BigDecimal splitQuantity = rows.stream().filter(row -> row.getConsumptionAllocationId().equals(711L))
                .map(ProjectOutsourcingOutputCostAllocationDO::getAllocatedInputQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal splitCost = rows.stream().filter(row -> row.getConsumptionAllocationId().equals(711L))
                .map(ProjectOutsourcingOutputCostAllocationDO::getAllocatedInputCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(new BigDecimal("1.0000"), splitQuantity);
        assertEquals(new BigDecimal("0.01"), splitCost);
    }

    @Test
    void testPrepareAndBuildOutputCostRows_usesCumulativeRoundingForFourOutputSegments() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Collections.singletonList(
                issueLot(601L, "1.0000", "0.02", 6011L)));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Collections.singletonList(601L))).thenReturn(Collections.emptyMap());
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Arrays.asList(301L, 301L, 301L, 301L))).thenReturn(Collections.emptyList());
        List<ProjectOutsourcingReceiptItemDO> items = Arrays.asList(
                outputItem(101L, "0.2500"),
                virtualOutflow(102L, 302L, "1.0000", "INPUT_CONSUMPTION"),
                outputItem(103L, "0.2500"), outputItem(105L, "0.2500"),
                outputItem(107L, "0.2500"));

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), items, cumulativeOrderItems("1.0000", "0.0000"), Arrays.asList(
                        mapping(101L, 601L, "0.2500"), mapping(103L, 601L, "0.2500"),
                        mapping(105L, 601L, "0.2500"), mapping(107L, 601L, "0.2500")));
        prepared.getVirtualAllocations().get(0).setId(711L);

        List<ProjectOutsourcingOutputCostAllocationDO> rows = planner.buildOutputCostRows(
                prepared, prepared.getVirtualAllocations());

        assertEquals(4, rows.size());
        assertFourOutputCostRow(rows.get(0), 101L, "0.01", "0.00", "0.04");
        assertFourOutputCostRow(rows.get(1), 103L, "0.00", "0.01", "0.04");
        assertFourOutputCostRow(rows.get(2), 105L, "0.01", "0.00", "0.04");
        assertFourOutputCostRow(rows.get(3), 107L, "0.00", "0.00", "0.00");
        assertEquals(new BigDecimal("0.02"), rows.stream()
                .map(ProjectOutsourcingOutputCostAllocationDO::getAllocatedInputCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(0, rows.stream()
                .filter(row -> row.getAllocatedInputCost().signum() < 0).count());
    }

    @Test
    void testPrepare_multipleOutputsCannotExceedReleasedQuantityInAggregate() {
        mockTwoOutputLots();
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Arrays.asList(301L, 301L))).thenReturn(Collections.emptyList());

        assertServiceException(() -> planner.prepare(
                order(), twoOutputs(), cumulativeOrderItems("1.0000"),
                Arrays.asList(mapping(101L, 601L, "1.0000"), mapping(103L, 602L, "1.0000"))),
                OUTSOURCING_QUANTITY_EXCEEDED);
    }

    @Test
    void testPrepareAndBuildOutputCostRows_persistsSignedTaxCorrectionOnHighestAllocation() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Arrays.asList(
                issueLot(601L, "0.6000", "1.00", 6011L),
                issueLot(602L, "0.1000", "1.00", 6021L),
                issueLot(603L, "0.2000", "1.00", 6031L)));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Arrays.asList(601L, 602L, 603L))).thenReturn(Collections.emptyMap());
        when(outputCostAllocationMapper.selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
                Arrays.asList(301L, 301L))).thenReturn(Collections.emptyList());
        List<ProjectOutsourcingReceiptItemDO> reverseIdItems = Arrays.asList(
                virtualOutflow(104L, 302L, "0.3000", "INPUT_CONSUMPTION"),
                outputItem(103L, "0.3000"),
                virtualOutflow(102L, 302L, "0.6000", "INPUT_CONSUMPTION"),
                outputItem(101L, "0.6000"));

        ProjectOutsourcingReceiptPostingPlanner.PreparedPosting prepared = planner.prepare(
                order(), reverseIdItems, cumulativeOrderItems("3.0000", "50.0000"), Arrays.asList(
                        mapping(101L, 601L, "0.6000"),
                        mapping(103L, 602L, "0.1000"),
                        mapping(103L, 603L, "0.2000")));

        assertServiceAmounts(prepared.getServiceAmountsByOutput().get(101L), "0.01", "0.00", "0.01");
        assertServiceAmounts(prepared.getServiceAmountsByOutput().get(103L), "0.00", "0.01", "-0.01");
        List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations = prepared.getVirtualAllocations();
        allocations.get(0).setId(711L);
        allocations.get(1).setId(721L);
        allocations.get(2).setId(722L);

        List<ProjectOutsourcingOutputCostAllocationDO> rows = planner.buildOutputCostRows(prepared, allocations);

        assertEquals(3, rows.size());
        assertEquals(721L, rows.get(1).getConsumptionAllocationId());
        assertServiceAmounts(rows.get(1), "0.00", "0.00", "0.00");
        assertEquals(722L, rows.get(2).getConsumptionAllocationId());
        assertServiceAmounts(rows.get(2), "0.00", "0.01", "-0.01");
    }

    private ProjectOutsourcingOrderDO order() {
        return ProjectOutsourcingOrderDO.builder().id(200L).projectId(400L).vendorId(600L)
                .vendorNameSnapshot("Vendor A").build();
    }

    private List<ProjectOutsourcingOrderItemDO> orderItems() {
        ProjectOutsourcingOrderItemDO output = ProjectOutsourcingOrderItemDO.builder().id(301L)
                .orderId(200L).itemRole("OUTPUT").materialId(501L).unitSnapshot("pcs")
                .plannedQuantity(new BigDecimal("5.0000")).cancelledQuantity(BigDecimal.ZERO)
                .settlementBasis("PROCESSED_OUTPUT").settlementQuantity(new BigDecimal("5.0000"))
                .taxIncludedUnitPrice(new BigDecimal("10.00")).taxRate(new BigDecimal("10.00")).build();
        ProjectOutsourcingOrderItemDO input = ProjectOutsourcingOrderItemDO.builder().id(302L)
                .orderId(200L).itemRole("INPUT").materialId(502L).unitSnapshot("kg")
                .plannedQuantity(new BigDecimal("5.0000")).cancelledQuantity(BigDecimal.ZERO).build();
        return Arrays.asList(output, input);
    }

    private List<ProjectOutsourcingReceiptItemDO> receiptItems() {
        ProjectOutsourcingReceiptItemDO output = ProjectOutsourcingReceiptItemDO.builder().id(101L)
                .receiptId(100L).orderItemId(301L).itemType("PROCESSED_OUTPUT").materialId(501L)
                .unitSnapshot("pcs").quantity(new BigDecimal("2.0000"))
                .targetWarehouseCode("WH-FINISHED").targetWarehouseName("Finished warehouse").build();
        ProjectOutsourcingReceiptItemDO input = ProjectOutsourcingReceiptItemDO.builder().id(102L)
                .receiptId(100L).orderItemId(302L).itemType("INPUT_CONSUMPTION").materialId(502L)
                .unitSnapshot("kg").quantity(new BigDecimal("2.0000"))
                .sourceWarehouseCode("outsourcing:600").sourceWarehouseName("Vendor A").build();
        return Arrays.asList(output, input);
    }

    private ProjectOutsourcingReceiptConsumptionMappingDO mapping(String quantity) {
        return mapping(101L, 601L, quantity);
    }

    private ProjectOutsourcingReceiptConsumptionMappingDO mapping(
            Long outputReceiptItemId, Long sourceIssueItemId, String quantity) {
        return ProjectOutsourcingReceiptConsumptionMappingDO.builder().receiptId(100L)
                .outputReceiptItemId(outputReceiptItemId).sortNo(0).sourceIssueItemId(sourceIssueItemId)
                .quantity(new BigDecimal(quantity)).build();
    }

    private ProjectOutsourcingIssueLotFactDO issueLot() {
        return issueLot(601L, "5.0000", "31.00", 6011L);
    }

    private ProjectOutsourcingIssueLotFactDO issueLot(
            Long issueItemId, String quantity, String unitCost, Long targetStockLedgerId) {
        return ProjectOutsourcingIssueLotFactDO.builder().issueItemId(issueItemId).orderItemId(302L)
                .materialId(502L).issuedQuantity(new BigDecimal(quantity))
                .inventoryUnitCost(new BigDecimal(unitCost)).targetStockLedgerId(targetStockLedgerId)
                .confirmedAt(LocalDateTime.of(2026, 7, 28, 10, 0)).build();
    }

    private ProjectOutsourcingOrderItemDO inputOrderItem() {
        return ProjectOutsourcingOrderItemDO.builder().id(302L).orderId(200L).itemRole("INPUT")
                .materialId(502L).unitSnapshot("kg").plannedQuantity(new BigDecimal("10.0000"))
                .cancelledQuantity(BigDecimal.ZERO).build();
    }

    private ProjectOutsourcingReceiptItemDO virtualOutflow(
            Long id, Long orderItemId, String quantity, String itemType) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).receiptId(100L).orderItemId(orderItemId)
                .itemType(itemType).materialId(502L).unitSnapshot("kg").quantity(new BigDecimal(quantity))
                .sourceWarehouseCode("outsourcing:600").sourceWarehouseName("Vendor A")
                .targetWarehouseCode("WH-FINISHED").targetWarehouseName("Finished warehouse").build();
    }

    private void mockTwoOutputLots() {
        when(issueItemMapper.selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
                Collections.singletonList(302L))).thenReturn(Arrays.asList(
                issueLot(601L, "1.0000", "1.00", 6011L),
                issueLot(602L, "1.0000", "1.00", 6021L)));
        when(virtualAllocationMapper.sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
                Arrays.asList(601L, 602L))).thenReturn(Collections.emptyMap());
    }

    private List<ProjectOutsourcingOrderItemDO> cumulativeOrderItems(String settlementQuantity) {
        return cumulativeOrderItems(settlementQuantity, "33.3333");
    }

    private List<ProjectOutsourcingOrderItemDO> cumulativeOrderItems(
            String settlementQuantity, String taxRate) {
        ProjectOutsourcingOrderItemDO output = ProjectOutsourcingOrderItemDO.builder().id(301L)
                .orderId(200L).itemRole("OUTPUT").materialId(501L).unitSnapshot("pcs")
                .plannedQuantity(new BigDecimal("4.0000")).cancelledQuantity(BigDecimal.ZERO)
                .settlementBasis("PROCESSED_OUTPUT").settlementQuantity(new BigDecimal(settlementQuantity))
                .taxIncludedUnitPrice(new BigDecimal("0.01")).taxRate(new BigDecimal(taxRate)).build();
        return Arrays.asList(output, inputOrderItem());
    }

    private List<ProjectOutsourcingReceiptItemDO> twoOutputs() {
        return Arrays.asList(
                virtualOutflow(104L, 302L, "1.0000", "INPUT_CONSUMPTION"), outputItem(103L),
                virtualOutflow(102L, 302L, "1.0000", "INPUT_CONSUMPTION"), outputItem(101L));
    }

    private ProjectOutsourcingReceiptItemDO outputItem(Long id) {
        return outputItem(id, "1.0000");
    }

    private ProjectOutsourcingReceiptItemDO outputItem(Long id, String quantity) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).receiptId(100L).orderItemId(301L)
                .itemType("PROCESSED_OUTPUT").materialId(501L).unitSnapshot("pcs")
                .quantity(new BigDecimal(quantity)).targetWarehouseCode("WH-FINISHED")
                .targetWarehouseName("Finished warehouse").build();
    }

    private void assertAllocation(ProjectOutsourcingVirtualOutflowAllocationDO allocation,
            Long outflowItemId, Long sourceIssueItemId, String quantity, String amount) {
        assertEquals(outflowItemId, allocation.getOutflowItemId());
        assertEquals(sourceIssueItemId, allocation.getSourceIssueItemId());
        assertEquals(new BigDecimal(quantity), allocation.getQuantity());
        assertEquals(new BigDecimal(amount), allocation.getAmount());
    }

    private void assertCostSegment(ProjectOutsourcingOutputCostAllocationDO row,
            Long outputReceiptItemId, Long consumptionAllocationId, String quantity, String cost) {
        assertEquals(outputReceiptItemId, row.getOutputReceiptItemId());
        assertEquals(consumptionAllocationId, row.getConsumptionAllocationId());
        assertEquals(new BigDecimal(quantity), row.getAllocatedInputQuantity());
        assertEquals(new BigDecimal(cost), row.getAllocatedInputCost());
    }

    private void assertFourOutputCostRow(ProjectOutsourcingOutputCostAllocationDO row,
            Long outputReceiptItemId, String inputCost, String serviceAmount, String unitCost) {
        assertCostSegment(row, outputReceiptItemId, 711L, "0.2500", inputCost);
        assertEquals(new BigDecimal("0.2500"), row.getOutputQuantity());
        assertEquals(new BigDecimal(serviceAmount), row.getServiceGrossAmount());
        assertEquals(new BigDecimal(serviceAmount), row.getServiceNetAmount());
        assertEquals(new BigDecimal("0.00"), row.getServiceTaxAmount());
        assertEquals(new BigDecimal(unitCost), row.getOutputUnitCost());
        assertEquals(new BigDecimal("0.00"), row.getRoundingRemainder());
    }

    private void assertServiceAmounts(ProjectOutsourcingAllocationService.ServiceAmounts amounts,
            String gross, String net, String tax) {
        assertEquals(new BigDecimal(gross), amounts.getGrossAmount());
        assertEquals(new BigDecimal(net), amounts.getNetAmount());
        assertEquals(new BigDecimal(tax), amounts.getTaxAmount());
    }

    private void assertServiceAmounts(ProjectOutsourcingOutputCostAllocationDO row,
            String gross, String net, String tax) {
        assertEquals(new BigDecimal(gross), row.getServiceGrossAmount());
        assertEquals(new BigDecimal(net), row.getServiceNetAmount());
        assertEquals(new BigDecimal(tax), row.getServiceTaxAmount());
    }

    private void assertMutation(ProjectStockMutationDTO mutation, String direction,
                                String warehouseCode, String unitPrice, String amount) {
        assertEquals(direction, mutation.getDirection());
        assertEquals(warehouseCode, mutation.getWarehouseCode());
        assertEquals(new BigDecimal(unitPrice), mutation.getUnitPrice());
        assertEquals(new BigDecimal(amount), mutation.getAmount());
    }

}
