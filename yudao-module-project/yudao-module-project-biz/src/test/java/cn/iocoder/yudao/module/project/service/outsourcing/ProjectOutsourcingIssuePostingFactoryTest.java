package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockMutationDTO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ProjectOutsourcingIssuePostingFactoryTest {

    private static final Long ISSUE_ID = 100L;
    private static final Long ITEM_ID = 101L;
    private static final Long PROJECT_ID = 400L;
    private static final Long MATERIAL_ID = 500L;

    private final ProjectOutsourcingIssuePostingFactory factory =
            new ProjectOutsourcingIssuePostingFactory();

    @Test
    void testFreezeValuationFactsNormalizesCostToMoneyScale() {
        ProjectOutsourcingIssueItemDO item = issueItem();
        ProjectMaterialDO material = material(new BigDecimal("12.340"));

        factory.freezeValuationFacts(Collections.singletonList(item),
                Collections.singletonMap(MATERIAL_ID, material));

        assertEquals(new BigDecimal("12.34"), item.getInventoryUnitCost());
    }

    @Test
    void testFreezeValuationFactsRejectsInvalidUnitAndCost() {
        ProjectOutsourcingIssueItemDO item = issueItem();
        ProjectMaterialDO wrongUnit = material(new BigDecimal("12.34")).setUnit("piece");
        assertServiceException(() -> factory.freezeValuationFacts(Collections.singletonList(item),
                Collections.singletonMap(MATERIAL_ID, wrongUnit)), OUTSOURCING_ORDER_ITEM_INVALID);

        assertInvalidCost(null);
        assertInvalidCost(new BigDecimal("-0.01"));
        assertInvalidCost(new BigDecimal("12.345"));
        assertInvalidCost(new BigDecimal("10000000000000000.00"));
    }

    @Test
    void testFreezeValuationFactsRejectsAmountOverflow() {
        ProjectOutsourcingIssueItemDO item = issueItem().setQuantity(new BigDecimal("2.0000"));
        ProjectMaterialDO material = material(new BigDecimal("9999999999999999.99"));

        assertServiceException(() -> factory.freezeValuationFacts(Collections.singletonList(item),
                Collections.singletonMap(MATERIAL_ID, material)), OUTSOURCING_ORDER_ITEM_INVALID);
    }

    @Test
    void testBuildPostingBatchCreatesForwardTwoLegMutations() {
        ProjectOutsourcingIssueItemDO item = issueItem().setInventoryUnitCost(new BigDecimal("12.34"));

        ProjectStockBatchPostReqDTO batch = factory.buildPostingBatch(issue(),
                Collections.singletonList(item), false);

        assertBatch(batch, "OSI:100:P", "POST");
        List<ProjectStockMutationDTO> mutations = batch.getMutations();
        assertEquals(2, mutations.size());
        assertMutation(mutations.get(0), "OUT", "WH-A", null, "OSI:100:101:SRC:P", null, true);
        assertMutation(mutations.get(1), "IN", "outsourcing:600", "Vendor A",
                "OSI:100:101:TGT:P", null, false);
    }

    @Test
    void testBuildPostingBatchCreatesReverseMutationsFromFrozenFacts() {
        ProjectOutsourcingIssueItemDO item = issueItem().setInventoryUnitCost(new BigDecimal("12.34"))
                .setSourceStockLedgerId(901L).setTargetStockLedgerId(902L);

        ProjectStockBatchPostReqDTO batch = factory.buildPostingBatch(issue(),
                Collections.singletonList(item), true);

        assertBatch(batch, "OSI:100:R", "REVERSE");
        List<ProjectStockMutationDTO> mutations = batch.getMutations();
        assertEquals(2, mutations.size());
        assertMutation(mutations.get(0), "IN", "WH-A", "Warehouse A",
                "OSI:100:101:SRC:R", 901L, true);
        assertMutation(mutations.get(1), "OUT", "outsourcing:600", "Vendor A",
                "OSI:100:101:TGT:R", 902L, true);
    }

    private void assertInvalidCost(BigDecimal referencePrice) {
        ProjectOutsourcingIssueItemDO item = issueItem();
        Map<Long, ProjectMaterialDO> materials = Collections.singletonMap(MATERIAL_ID, material(referencePrice));
        assertServiceException(() -> factory.freezeValuationFacts(Collections.singletonList(item), materials),
                OUTSOURCING_ORDER_ITEM_INVALID);
    }

    private ProjectOutsourcingIssueDO issue() {
        return ProjectOutsourcingIssueDO.builder().id(ISSUE_ID).projectId(PROJECT_ID).build();
    }

    private ProjectOutsourcingIssueItemDO issueItem() {
        return ProjectOutsourcingIssueItemDO.builder().id(ITEM_ID).issueId(ISSUE_ID)
                .materialId(MATERIAL_ID).unitSnapshot("kg").quantity(new BigDecimal("2.0000"))
                .sourceWarehouseCode("WH-A").sourceWarehouseName("Warehouse A")
                .targetWarehouseCode("outsourcing:600").targetWarehouseName("Vendor A").build();
    }

    private ProjectMaterialDO material(BigDecimal referencePrice) {
        return ProjectMaterialDO.builder().id(MATERIAL_ID).unit("kg").referencePrice(referencePrice).build();
    }

    private void assertBatch(ProjectStockBatchPostReqDTO batch, String requestId, String action) {
        assertEquals(requestId, batch.getRequestId());
        assertEquals(action, batch.getAction());
        assertEquals("OUTSOURCING_ISSUE", batch.getBizType());
        assertEquals(ISSUE_ID, batch.getBizId());
    }

    private void assertMutation(ProjectStockMutationDTO mutation, String direction, String warehouseCode,
                                String warehouseName, String idempotencyKey, Long reverseSourceLedgerId,
                                boolean existingScopeRequired) {
        assertEquals(MATERIAL_ID, mutation.getMaterialId());
        assertEquals(PROJECT_ID, mutation.getProjectId());
        assertEquals(warehouseCode, mutation.getWarehouseCode());
        if (warehouseName == null) {
            assertNull(mutation.getWarehouseName());
        } else {
            assertEquals(warehouseName, mutation.getWarehouseName());
        }
        assertEquals(direction, mutation.getDirection());
        assertEquals(new BigDecimal("2.0000"), mutation.getQuantity());
        assertEquals("kg", mutation.getUnit());
        assertEquals(new BigDecimal("12.34"), mutation.getUnitPrice());
        assertEquals(new BigDecimal("24.68"), mutation.getAmount());
        assertEquals(idempotencyKey, mutation.getIdempotencyKey());
        assertEquals(reverseSourceLedgerId, mutation.getReverseSourceLedgerId());
        assertEquals(existingScopeRequired, mutation.getExistingScopeRequired());
    }

}
