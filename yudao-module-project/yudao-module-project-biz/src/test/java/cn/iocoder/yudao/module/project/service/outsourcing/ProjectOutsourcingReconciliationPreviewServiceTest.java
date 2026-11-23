package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.*;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.*;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyCollection;

class ProjectOutsourcingReconciliationPreviewServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectOutsourcingReconciliationPreviewService service;
    @Mock private ProjectOutsourcingReconciliationMapper reconciliationMapper;
    @Mock private ProjectOutsourcingOrderMapper orderMapper;
    @Mock private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Mock private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Mock private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Mock private ProjectOutsourcingReconciliationChargeMapper chargeMapper;
    @Mock private ProjectOutsourcingReconciliationLossMapper lossMapper;
    @Mock private ProjectOutsourcingReconciliationCancelSnapshotMapper cancelSnapshotMapper;
    @Spy private ProjectOutsourcingReconciliationPolicy reconciliationPolicy = new ProjectOutsourcingReconciliationPolicy();
    @Spy private ProjectOutsourcingRepairSettlementPlanner repairSettlementPlanner =
            new ProjectOutsourcingRepairSettlementPlanner(new ProjectOutsourcingSettlementCalculator());

    @Test
    void previewUsesFormalPlannerWithoutWritingOrMutatingDraft() {
        ProjectOutsourcingReconciliationDO document = arrange("DRAFT", "2", "-1.23");
        ProjectOutsourcingRepairSettlementPlanner.Plan result = service.preview(1L);
        assertEquals(new BigDecimal("18.75"), result.getSummary().getPayableAmount());
        assertEquals(new BigDecimal("19.98"), result.getSummary().getServiceGrossAmount());
        assertEquals(2, result.getCharges().size());
        assertEquals(new BigDecimal("2"), result.getCharges().get(0).getQuantity());
        assertEquals("折扣", result.getCharges().get(1).getRemark());
        assertEquals("DRAFT", document.getStatus());
        assertEquals(BigDecimal.ZERO, document.getPayableAmount());
        verify(reconciliationMapper).selectVisibleById(1L);
        verify(orderMapper).selectById(2L);
        verify(orderItemMapper).selectListByOrderId(2L);
        verify(chargeMapper).selectListByReconciliationId(1L);
        verify(lossMapper).selectListByReconciliationId(1L);
        verify(cancelSnapshotMapper).selectListByReconciliationId(1L);
        verify(issueItemMapper).selectConfirmedItemsByOrderItemIds(Collections.singletonList(11L));
        verify(receiptItemMapper).selectConfirmedItemsByOrderItemIds(Arrays.asList(11L, 12L));
        verifyNoMoreInteractions(reconciliationMapper, orderMapper, orderItemMapper, chargeMapper,
                lossMapper, cancelSnapshotMapper, issueItemMapper, receiptItemMapper);
    }

    @Test
    void manualAmountIsReturnedByPreviewWithoutChangingSavedDraft() {
        ProjectOutsourcingReconciliationDO document = arrange("DRAFT", "2", "0");
        document.setFinalPayableAmount(new BigDecimal("280.00"));
        document.setFinalTaxRate(new BigDecimal("13"));
        document.setFinalNetPayableAmount(new BigDecimal("247.78761062"));

        ProjectOutsourcingRepairSettlementPlanner.Plan plan = service.preview(1L);

        assertEquals(new BigDecimal("280.00"), plan.getFinalPayableAmount());
        assertEquals(new BigDecimal("13"), plan.getFinalTaxRate());
        assertEquals(new BigDecimal("247.78761062"), plan.getFinalNetPayableAmount());
        assertEquals(new BigDecimal("247.78761062"), plan.getSummary().getPayableAmount());
        assertEquals(new BigDecimal("19.98"), plan.getSummary().getServiceGrossAmount());
        assertEquals(BigDecimal.ZERO, document.getPayableAmount());
        assertEquals("DRAFT", document.getStatus());
    }

    @Test
    void invisibleDraftCannotReadRelatedFacts() {
        assertThrows(ServiceException.class, () -> service.preview(404L));
        verifyNoInteractions(orderMapper, orderItemMapper, chargeMapper, lossMapper,
                cancelSnapshotMapper, issueItemMapper, receiptItemMapper, repairSettlementPlanner);
    }

    @Test
    void confirmedDocumentIsNotPreviewable() {
        arrange("CONFIRMED", "2", "0");
        assertThrows(ServiceException.class, () -> service.preview(1L));
        verifyNoInteractions(orderMapper, issueItemMapper, receiptItemMapper, repairSettlementPlanner);
    }

    @Test
    void rejectsUnbalancedReturnsInsteadOfShowingZero() {
        arrange("DRAFT", "1", "0");
        ServiceException error = assertThrows(ServiceException.class, () -> service.preview(1L));
        assertTrue(error.getMessage().contains("发出数量必须等于"));
    }

    @Test
    void rejectsNegativePayableUsingFormalRule() {
        arrange("DRAFT", "2", "-20");
        ServiceException error = assertThrows(ServiceException.class, () -> service.preview(1L));
        assertTrue(error.getMessage().contains("应付金额 -0.02 元不能为负数"));
    }

    @Test
    void laterPreviewRecalculatesCurrentReturnsWithoutCaching() {
        arrange("DRAFT", "2", "0");
        assertEquals(new BigDecimal("19.98"), service.preview(1L).getSummary().getPayableAmount());
        when(receiptItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection())).thenReturn(Arrays.asList(
                ProjectOutsourcingReceiptItemDO.builder().orderItemId(12L).quantity(BigDecimal.ONE).build(),
                ProjectOutsourcingReceiptItemDO.builder().orderItemId(11L).quantity(BigDecimal.ONE).build()));
        assertEquals(new BigDecimal("9.99"), service.preview(1L).getSummary().getPayableAmount());
    }

    private ProjectOutsourcingReconciliationDO arrange(String status, String returned, String adjustment) {
        ProjectOutsourcingReconciliationDO document = ProjectOutsourcingReconciliationDO.builder()
                .id(1L).orderId(2L).projectId(3L).status(status).activeSlot(1)
                .adjustmentAmount(new BigDecimal(adjustment)).payableAmount(BigDecimal.ZERO).build();
        when(reconciliationMapper.selectVisibleById(1L)).thenReturn(document);
        if (!"DRAFT".equals(status)) return document;
        when(orderMapper.selectById(2L)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(2L).projectId(3L).virtualFlow(true).orderType("REPAIR").status("PENDING_RECONCILIATION").build());
        when(orderItemMapper.selectListByOrderId(2L)).thenReturn(Arrays.asList(
                ProjectOutsourcingOrderItemDO.builder().id(11L).itemRole("INPUT").plannedQuantity(new BigDecimal("2"))
                        .taxIncludedUnitPrice(new BigDecimal("9.99")).taxRate(BigDecimal.ZERO).build(),
                ProjectOutsourcingOrderItemDO.builder().id(12L).itemRole("OUTPUT").returnOfItemId(11L)
                        .plannedQuantity(new BigDecimal("2")).build()));
        when(issueItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectOutsourcingIssueItemDO.builder().orderItemId(11L).quantity(new BigDecimal("2")).build()));
        when(receiptItemMapper.selectConfirmedItemsByOrderItemIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectOutsourcingReceiptItemDO.builder().orderItemId(12L).quantity(new BigDecimal(returned)).build()));
        if (new BigDecimal(adjustment).signum() != 0) {
            when(chargeMapper.selectListByReconciliationId(1L)).thenReturn(Collections.singletonList(
                    ProjectOutsourcingReconciliationChargeDO.builder().chargeType("OTHER_ADJUSTMENT")
                            .grossAmount(new BigDecimal(adjustment)).netAmount(new BigDecimal(adjustment))
                            .taxAmount(BigDecimal.ZERO).remark("折扣").build()));
        }
        return document;
    }
}
