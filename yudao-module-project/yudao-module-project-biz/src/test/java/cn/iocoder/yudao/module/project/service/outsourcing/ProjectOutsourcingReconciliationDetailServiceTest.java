package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationChargeMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationLossMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVirtualOutflowAllocationMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationReceiptSnapshotDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectOutsourcingReconciliationDetailServiceTest extends BaseMockitoUnitTest {

    @InjectMocks private ProjectOutsourcingReconciliationServiceImpl service;
    @Mock private ProjectOutsourcingReconciliationMapper reconciliationMapper;
    @Mock private ProjectOutsourcingOrderMapper orderMapper;
    @Mock private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Mock private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Mock private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Mock private ProjectOutsourcingReconciliationChargeMapper chargeMapper;
    @Mock private ProjectOutsourcingReconciliationLossMapper lossMapper;
    @Mock private ProjectOutsourcingReconciliationCancelSnapshotMapper cancelSnapshotMapper;
    @Mock private ProjectOutsourcingVirtualOutflowAllocationMapper virtualAllocationMapper;
    @Mock private ProjectStockLedgerMapper stockLedgerMapper;
    @Mock private ProjectCostLedgerMapper costLedgerMapper;
    @Mock private ProjectOperationLogMapper operationLogMapper;

    @Test
    void processingDetailAggregatesEveryInputItemSeparately() {
        arrangeHeader("PROCESSING", Arrays.asList(input(11L), input(12L), output(21L, null)));
        when(issueItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection())).thenReturn(Arrays.asList(
                issue(101L, 11L, "10.0000"), issue(102L, 12L, "20.0000")));
        when(receiptItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection())).thenReturn(Arrays.asList(
                receipt(201L, 11L, "INPUT_CONSUMPTION", "6.0000"),
                receipt(202L, 11L, "UNUSED_INPUT_RETURN", "1.0000"),
                receipt(203L, 12L, "INPUT_CONSUMPTION", "17.0000")));
        when(lossMapper.selectListByReconciliationId(1L)).thenReturn(Arrays.asList(
                loss(11L, "COMPANY", "2.0000"), loss(11L, "VENDOR", "1.0000"),
                loss(12L, "COMPANY", "3.0000")));

        ProjectOutsourcingReconciliationDetailDTO detail = service.getReconciliationDetail(1L);

        assertEquals(2, detail.getInputQuantityFacts().size());
        assertFact(detail.getInputQuantityFacts().get(0), 11L,
                "10.0000", "6.0000", "1.0000", "0.0000", "2.0000", "1.0000");
        assertFact(detail.getInputQuantityFacts().get(1), 12L,
                "20.0000", "17.0000", "0.0000", "0.0000", "3.0000", "0.0000");
    }

    @Test
    void repairDetailMapsPairedOutputReturnBackToInput() {
        arrangeHeader("REPAIR", Arrays.asList(input(11L), output(21L, 11L)));
        when(issueItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection()))
                .thenReturn(Collections.singletonList(issue(101L, 11L, "3.0000")));
        when(receiptItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection()))
                .thenReturn(Collections.singletonList(receipt(201L, 21L, "REPAIRED_RETURN", "2.5000")));
        when(lossMapper.selectListByReconciliationId(1L)).thenReturn(Arrays.asList(
                loss(11L, "COMPANY", "0.2500"), loss(11L, "VENDOR", "0.2500")));

        ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact fact =
                service.getReconciliationDetail(1L).getInputQuantityFacts().get(0);

        assertFact(fact, 11L, "3.0000", "0.0000", "0.0000", "2.5000", "0.2500", "0.2500");
    }

    @Test
    void reversedManualDetailReadsFrozenReceiptAndQuantitiesWithoutLiveReturnReads() {
        arrangeHeader("REPAIR", Arrays.asList(input(11L), output(21L, 11L)));
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 11, 20, 8, 30);
        ProjectOutsourcingReconciliationReceiptSnapshotDTO receipt = new ProjectOutsourcingReconciliationReceiptSnapshotDTO()
                .setId(987654321012345678L).setReceiptNo("RCPT-1").setStatus("CONFIRMED").setConfirmedAt(confirmedAt)
                .setItems(Arrays.asList(
                        new ProjectOutsourcingReconciliationReceiptSnapshotDTO.Item()
                                .setId(201L).setOrderItemId(21L).setItemType("REPAIRED_RETURN").setQuantity(new BigDecimal("3.0000")),
                        new ProjectOutsourcingReconciliationReceiptSnapshotDTO.Item()
                                .setId(202L).setOrderItemId(11L).setItemType("UNUSED_INPUT_RETURN").setQuantity(new BigDecimal("2.0000"))));
        ProjectOutsourcingReconciliationDO document = reconciliationMapper.selectVisibleById(1L);
        document.setStatus("REVERSED");
        document.setFinalPayableAmount(new BigDecimal("280.00"));
        document.setReceiptSnapshotJson(JsonUtils.toJsonString(Collections.singletonList(receipt)));

        ProjectOutsourcingReconciliationDetailDTO detail = service.getReconciliationDetail(1L);

        assertEquals(Collections.singletonList(receipt), detail.getReceiptSnapshots());
        assertFact(detail.getInputQuantityFacts().get(0), 11L,
                "5.0000", "0.0000", "2.0000", "3.0000", "0.0000", "0.0000");
        assertFalse(JsonUtils.toJsonString(document).contains("RCPT-1"));
        verifyNoInteractions(issueItemMapper, receiptItemMapper);
    }

    @Test
    void invisibleReconciliationReturnsNullBeforeRelatedQueries() {
        when(reconciliationMapper.selectVisibleById(404L)).thenReturn(null);

        assertNull(service.getReconciliationDetail(404L));

        verifyNoInteractions(orderMapper, orderItemMapper, issueItemMapper, receiptItemMapper,
                chargeMapper, lossMapper, cancelSnapshotMapper, virtualAllocationMapper,
                stockLedgerMapper, costLedgerMapper, operationLogMapper);
    }

    @Test
    void detailIncludesOriginalAndReverseCostsForSameReconciliation() {
        arrangeHeader("REPAIR", Collections.emptyList());
        cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO original =
                cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO.builder()
                        .id(10L).amount(new BigDecimal("9.99")).build();
        cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO reversal =
                cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO.builder()
                        .id(11L).reverseSourceId(10L).amount(new BigDecimal("-9.99")).build();
        when(costLedgerMapper.selectListBySource("outsourcing_reconciliation", 1L))
                .thenReturn(Collections.singletonList(original));
        when(costLedgerMapper.selectListBySource("outsourcing_reconciliation_reverse", 1L))
                .thenReturn(Collections.singletonList(reversal));
        assertEquals(Arrays.asList(original, reversal), service.getReconciliationDetail(1L).getCostLedgers());
    }

    private void arrangeHeader(String orderType, List<ProjectOutsourcingOrderItemDO> items) {
        when(reconciliationMapper.selectVisibleById(1L)).thenReturn(
                ProjectOutsourcingReconciliationDO.builder().id(1L).orderId(2L).projectId(3L).build());
        when(orderMapper.selectById(2L)).thenReturn(
                ProjectOutsourcingOrderDO.builder().id(2L).projectId(3L).orderType(orderType).build());
        when(orderItemMapper.selectListByOrderId(2L)).thenReturn(items);
        when(chargeMapper.selectListByReconciliationId(1L)).thenReturn(Collections.emptyList());
        when(cancelSnapshotMapper.selectListByReconciliationId(1L)).thenReturn(Collections.emptyList());
        when(virtualAllocationMapper.selectListByOutflow("OUTSOURCING_RECONCILIATION", 1L))
                .thenReturn(Collections.emptyList());
        when(stockLedgerMapper.selectListByBiz("OUTSOURCING_RECONCILIATION", 1L))
                .thenReturn(Collections.emptyList());
        when(costLedgerMapper.selectListBySource("outsourcing_reconciliation", 1L))
                .thenReturn(Collections.emptyList());
        when(operationLogMapper.selectListByObjectCodeAndBizId("project_outsourcing_reconciliation", 1L))
                .thenReturn(Collections.emptyList());
    }

    private ProjectOutsourcingOrderItemDO input(Long id) {
        return ProjectOutsourcingOrderItemDO.builder().id(id).itemRole("INPUT").build();
    }

    private ProjectOutsourcingOrderItemDO output(Long id, Long returnOfItemId) {
        return ProjectOutsourcingOrderItemDO.builder().id(id).itemRole("OUTPUT")
                .returnOfItemId(returnOfItemId).build();
    }

    private ProjectOutsourcingIssueItemDO issue(Long id, Long orderItemId, String quantity) {
        return ProjectOutsourcingIssueItemDO.builder().id(id).orderItemId(orderItemId)
                .quantity(new BigDecimal(quantity)).build();
    }

    private ProjectOutsourcingReceiptItemDO receipt(Long id, Long orderItemId, String itemType,
            String quantity) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).orderItemId(orderItemId).itemType(itemType)
                .quantity(new BigDecimal(quantity)).build();
    }

    private ProjectOutsourcingReconciliationLossDO loss(Long orderItemId, String responsibility,
            String quantity) {
        return ProjectOutsourcingReconciliationLossDO.builder().orderItemId(orderItemId)
                .responsibility(responsibility).quantity(new BigDecimal(quantity)).build();
    }

    private void assertFact(ProjectOutsourcingReconciliationDetailDTO.InputQuantityFact actual,
            Long itemId, String issued, String consumed, String unused, String repaired,
            String companyLoss, String vendorLoss) {
        assertEquals(itemId, actual.getOrderItemId());
        assertEquals(new BigDecimal(issued), actual.getNetIssuedQuantity());
        assertEquals(new BigDecimal(consumed), actual.getNetConsumedQuantity());
        assertEquals(new BigDecimal(unused), actual.getNetUnusedReturnQuantity());
        assertEquals(new BigDecimal(repaired), actual.getNetRepairedReturnQuantity());
        assertEquals(new BigDecimal(companyLoss), actual.getCompanyLossQuantity());
        assertEquals(new BigDecimal(vendorLoss), actual.getVendorLossQuantity());
    }
}
