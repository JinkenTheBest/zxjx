package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReceiptCostPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectOutsourcingReceiptFrozenFactValidatorTest {

    private ProjectOutsourcingReceiptFrozenFactValidator validator;
    private List<ProjectOutsourcingReceiptItemDO> items;
    private List<ProjectOutsourcingReceiptConsumptionMappingDO> mappings;
    private List<ProjectOutsourcingVirtualOutflowAllocationDO> allocations;
    private List<ProjectOutsourcingOutputCostAllocationDO> costs;

    @BeforeEach
    void setUp() {
        validator = new ProjectOutsourcingReceiptFrozenFactValidator(
                new ProjectOutsourcingReceiptCostPolicy(new ProjectOutsourcingAllocationServiceImpl()));
        items = Arrays.asList(output(101L), input(102L));
        mappings = Arrays.asList(mapping(1L, 601L, "1.0000"), mapping(2L, 602L, "1.0000"));
        allocations = Arrays.asList(
                allocation(711L, 601L, "1.0000", "10.00", "10.00"),
                allocation(712L, 602L, "1.0000", "20.00", "20.00"));
        costs = Arrays.asList(
                cost(711L, "1.0000", "10.00", "0.00", "0.00", "0.00", "35.00", "0.00"),
                cost(712L, "1.0000", "20.00", "5.50", "5.00", "0.50", "35.00", "0.00"));
    }

    @Test
    void testValidate_buildsFrozenValuesFromExactMappingsAndCarrierFacts() {
        ProjectOutsourcingReceiptFrozenFactValidator.ValidatedFrozenFacts result =
                validator.validate(100L, items, mappings, allocations, costs);

        assertMoney("30.00", result.getValue(102L).getAmount());
        assertMoney("35.00", result.getValue(101L).getAmount());
        assertMoney("35.00", result.getValue(101L).getUnitCost());
    }

    @Test
    void testValidate_rejectsCostSegmentMovedToWrongOutputAlthoughParentTotalsStillMatch() {
        items = Arrays.asList(output(101L), output(103L), input(102L));
        costs.get(0).setOutputReceiptItemId(103L);

        assertInvalid();
    }

    @Test
    void testValidate_rejectsMappingQuantityThatDoesNotMatchFrozenSegment() {
        mappings.get(0).setQuantity(new BigDecimal("0.5000"));

        assertInvalid();
    }

    @Test
    void testValidate_rejectsDuplicateOrMissingMoneyCarrier() {
        costs.get(0).setServiceGrossAmount(new BigDecimal("1.10"));
        costs.get(0).setServiceNetAmount(new BigDecimal("1.00"));
        costs.get(0).setServiceTaxAmount(new BigDecimal("0.10"));
        assertInvalid();

        setUp();
        costs.get(1).setServiceGrossAmount(BigDecimal.ZERO.setScale(2));
        costs.get(1).setServiceNetAmount(BigDecimal.ZERO.setScale(2));
        costs.get(1).setServiceTaxAmount(BigDecimal.ZERO.setScale(2));
        assertInvalid();
    }

    @Test
    void testValidate_rejectsGrossNetTaxAndRoundingValuationCorruption() {
        costs.get(1).setServiceTaxAmount(new BigDecimal("0.40"));
        assertInvalid();

        setUp();
        costs.get(1).setRoundingRemainder(new BigDecimal("0.01"));
        assertInvalid();
    }

    private void assertInvalid() {
        assertServiceException(() -> validator.validate(100L, items, mappings, allocations, costs),
                OUTSOURCING_PERSISTENCE_FAILED);
    }

    private static ProjectOutsourcingReceiptItemDO output(Long id) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).receiptId(100L)
                .itemType("PROCESSED_OUTPUT").quantity(new BigDecimal("1.0000"))
                .targetWarehouseCode("WH-FINISHED").targetStockLedgerId(9000L + id).build();
    }

    private static ProjectOutsourcingReceiptItemDO input(Long id) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).receiptId(100L)
                .itemType("INPUT_CONSUMPTION").quantity(new BigDecimal("2.0000"))
                .sourceWarehouseCode("outsourcing:600").sourceStockLedgerId(8000L + id).build();
    }

    private static ProjectOutsourcingReceiptConsumptionMappingDO mapping(
            Long sortNo, Long sourceIssueItemId, String quantity) {
        return ProjectOutsourcingReceiptConsumptionMappingDO.builder().receiptId(100L)
                .outputReceiptItemId(101L).sortNo(sortNo.intValue()).sourceIssueItemId(sourceIssueItemId)
                .quantity(new BigDecimal(quantity)).build();
    }

    private static ProjectOutsourcingVirtualOutflowAllocationDO allocation(
            Long id, Long sourceIssueItemId, String quantity, String unitCost, String amount) {
        return ProjectOutsourcingVirtualOutflowAllocationDO.builder().id(id)
                .outflowType("OUTSOURCING_RECEIPT").outflowId(100L).outflowItemId(102L)
                .sourceIssueItemId(sourceIssueItemId).sourceStockLedgerId(7000L + id)
                .quantity(new BigDecimal(quantity)).unitCost(new BigDecimal(unitCost))
                .amount(new BigDecimal(amount)).build();
    }

    private static ProjectOutsourcingOutputCostAllocationDO cost(
            Long allocationId, String quantity, String inputCost,
            String serviceGross, String serviceNet, String serviceTax,
            String outputUnitCost, String remainder) {
        return ProjectOutsourcingOutputCostAllocationDO.builder().outputReceiptItemId(101L)
                .consumptionAllocationId(allocationId).allocatedInputQuantity(new BigDecimal(quantity))
                .allocatedInputCost(new BigDecimal(inputCost)).outputQuantity(new BigDecimal("1.0000"))
                .serviceGrossAmount(new BigDecimal(serviceGross)).serviceNetAmount(new BigDecimal(serviceNet))
                .serviceTaxAmount(new BigDecimal(serviceTax)).outputUnitCost(new BigDecimal(outputUnitCost))
                .roundingRemainder(new BigDecimal(remainder)).build();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
