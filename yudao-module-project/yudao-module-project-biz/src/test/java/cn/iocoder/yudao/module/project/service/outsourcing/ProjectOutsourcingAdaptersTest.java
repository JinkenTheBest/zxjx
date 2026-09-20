package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingIssueAdapter;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingOrderAdapter;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingReconciliationAdapter;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingReceiptAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintFieldData;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingIssueAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingOrderAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingReconciliationAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingReceiptAdapter;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectOutsourcingAdaptersTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPrintOutsourcingOrderAdapter orderPrintAdapter;
    @InjectMocks
    private ProjectPrintOutsourcingIssueAdapter issuePrintAdapter;
    @InjectMocks
    private ProjectPrintOutsourcingReceiptAdapter receiptPrintAdapter;
    @InjectMocks
    private ProjectPrintOutsourcingReconciliationAdapter reconciliationPrintAdapter;
    @InjectMocks
    private ProjectAttachmentOutsourcingOrderAdapter orderAttachmentAdapter;
    @InjectMocks
    private ProjectAttachmentOutsourcingIssueAdapter issueAttachmentAdapter;
    @InjectMocks
    private ProjectAttachmentOutsourcingReceiptAdapter receiptAttachmentAdapter;
    @InjectMocks
    private ProjectAttachmentOutsourcingReconciliationAdapter reconciliationAttachmentAdapter;

    @Mock
    private ProjectOutsourcingOrderService orderService;
    @Mock
    private ProjectOutsourcingIssueService issueService;
    @Mock
    private ProjectOutsourcingReceiptService receiptService;
    @Mock
    private ProjectOutsourcingReconciliationService reconciliationService;

    @Test
    void testOrderPrintAdapterLoadsVisibleHeaderThroughScopedService() {
        LocalDate plannedStartDate = LocalDate.of(2026, 7, 28);
        LocalDate plannedEndDate = LocalDate.of(2026, 8, 8);
        LocalDateTime releasedAt = LocalDateTime.of(2026, 7, 28, 9, 30);
        LocalDateTime reconciliationTime = LocalDateTime.of(2026, 8, 9, 15, 0);
        ProjectOutsourcingOrderDO order = ProjectOutsourcingOrderDO.builder()
                .id(11L)
                .orderNo("OUT-ORDER-001")
                .projectId(101L)
                .planApprovalId(201L)
                .vendorId(301L)
                .vendorCodeSnapshot("V-001")
                .vendorNameSnapshot("外协供应商甲")
                .orderType("PROCESSING")
                .currency("CNY")
                .plannedStartDate(plannedStartDate)
                .plannedEndDate(plannedEndDate)
                .status("RELEASED")
                .releasedBy(401L)
                .releasedAt(releasedAt)
                .reconciliationTime(reconciliationTime)
                .cancelReason("调整计划")
                .remark("订单备注")
                .build();
        when(orderService.getOrder(11L)).thenReturn(order);

        ProjectPrintFieldData data = orderPrintAdapter.loadFieldData(11L);

        assertEquals("project_outsourcing_order", orderPrintAdapter.getObjectCode());
        assertEquals(Arrays.asList("id", "orderNo", "projectId", "planApprovalId", "vendorId",
                        "vendorCodeSnapshot", "vendorNameSnapshot", "orderType", "currency", "plannedStartDate",
                        "plannedEndDate", "status", "releasedBy", "releasedAt", "reconciliationTime",
                        "cancelReason", "remark"),
                new ArrayList<>(orderPrintAdapter.getFixedFieldCodes()));
        assertFieldData(data, linkedMap(
                "id", 11L,
                "orderNo", "OUT-ORDER-001",
                "projectId", 101L,
                "planApprovalId", 201L,
                "vendorId", 301L,
                "vendorCodeSnapshot", "V-001",
                "vendorNameSnapshot", "外协供应商甲",
                "orderType", "PROCESSING",
                "currency", "CNY",
                "plannedStartDate", plannedStartDate,
                "plannedEndDate", plannedEndDate,
                "status", "RELEASED",
                "releasedBy", 401L,
                "releasedAt", releasedAt,
                "reconciliationTime", reconciliationTime,
                "cancelReason", "调整计划",
                "remark", "订单备注"));
        verify(orderService).getOrder(11L);
    }

    @Test
    void testOrderAdaptersRejectInvisibleHeader() {
        assertNull(orderPrintAdapter.loadFieldData(404L));
        assertNull(orderAttachmentAdapter.findProjectId(404L));

        assertEquals("project_outsourcing_order", orderAttachmentAdapter.getObjectCode());
        verify(orderService, times(2)).getOrder(404L);
    }

    @Test
    void testOrderAttachmentAdapterResolvesVisibleProjectThroughScopedService() {
        when(orderService.getOrder(12L)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(12L).projectId(102L).build());

        assertEquals("project_outsourcing_order", orderAttachmentAdapter.getObjectCode());
        assertEquals(102L, orderAttachmentAdapter.findProjectId(12L));
        verify(orderService).getOrder(12L);
    }

    @Test
    void testIssuePrintAdapterLoadsVisibleHeaderThroughScopedService() {
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 7, 29, 10, 0);
        LocalDateTime reversedAt = LocalDateTime.of(2026, 7, 30, 11, 0);
        ProjectOutsourcingIssueDO issue = ProjectOutsourcingIssueDO.builder()
                .id(21L)
                .issueNo("OUT-ISSUE-001")
                .orderId(11L)
                .projectId(101L)
                .status("REVERSED")
                .confirmedBy(402L)
                .confirmedAt(confirmedAt)
                .reversedBy(403L)
                .reversedAt(reversedAt)
                .reverseReason("发料冲销")
                .remark("发料备注")
                .build();
        when(issueService.getIssue(21L)).thenReturn(issue);

        ProjectPrintFieldData data = issuePrintAdapter.loadFieldData(21L);

        assertEquals("project_outsourcing_issue", issuePrintAdapter.getObjectCode());
        assertEquals(Arrays.asList("id", "issueNo", "orderId", "projectId", "status", "confirmedBy",
                        "confirmedAt", "reversedBy", "reversedAt", "reverseReason", "remark"),
                new ArrayList<>(issuePrintAdapter.getFixedFieldCodes()));
        assertFieldData(data, linkedMap(
                "id", 21L,
                "issueNo", "OUT-ISSUE-001",
                "orderId", 11L,
                "projectId", 101L,
                "status", "REVERSED",
                "confirmedBy", 402L,
                "confirmedAt", confirmedAt,
                "reversedBy", 403L,
                "reversedAt", reversedAt,
                "reverseReason", "发料冲销",
                "remark", "发料备注"));
        verify(issueService).getIssue(21L);
    }

    @Test
    void testIssueAdaptersRejectInvisibleHeader() {
        assertNull(issuePrintAdapter.loadFieldData(404L));
        assertNull(issueAttachmentAdapter.findProjectId(404L));

        assertEquals("project_outsourcing_issue", issueAttachmentAdapter.getObjectCode());
        verify(issueService, times(2)).getIssue(404L);
    }

    @Test
    void testIssueAttachmentAdapterResolvesVisibleProjectThroughScopedService() {
        when(issueService.getIssue(22L)).thenReturn(ProjectOutsourcingIssueDO.builder()
                .id(22L).projectId(103L).build());

        assertEquals("project_outsourcing_issue", issueAttachmentAdapter.getObjectCode());
        assertEquals(103L, issueAttachmentAdapter.findProjectId(22L));
        verify(issueService).getIssue(22L);
    }

    @Test
    void testReceiptPrintAdapterLoadsVisibleHeaderThroughScopedService() {
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 7, 31, 14, 0);
        LocalDateTime reversedAt = LocalDateTime.of(2026, 8, 1, 16, 0);
        ProjectOutsourcingReceiptDO receipt = ProjectOutsourcingReceiptDO.builder()
                .id(31L)
                .receiptNo("OUT-RECEIPT-001")
                .orderId(11L)
                .projectId(101L)
                .status("REVERSED")
                .confirmedBy(404L)
                .confirmedAt(confirmedAt)
                .reversedBy(405L)
                .reversedAt(reversedAt)
                .reverseReason("收货冲销")
                .remark("收货备注")
                .build();
        when(receiptService.getReceipt(31L)).thenReturn(receipt);

        ProjectPrintFieldData data = receiptPrintAdapter.loadFieldData(31L);

        assertEquals("project_outsourcing_receipt", receiptPrintAdapter.getObjectCode());
        assertEquals(Arrays.asList("id", "receiptNo", "orderId", "projectId", "status", "confirmedBy",
                        "confirmedAt", "reversedBy", "reversedAt", "reverseReason", "remark"),
                new ArrayList<>(receiptPrintAdapter.getFixedFieldCodes()));
        assertFieldData(data, linkedMap(
                "id", 31L,
                "receiptNo", "OUT-RECEIPT-001",
                "orderId", 11L,
                "projectId", 101L,
                "status", "REVERSED",
                "confirmedBy", 404L,
                "confirmedAt", confirmedAt,
                "reversedBy", 405L,
                "reversedAt", reversedAt,
                "reverseReason", "收货冲销",
                "remark", "收货备注"));
        verify(receiptService).getReceipt(31L);
    }

    @Test
    void testReceiptAdaptersRejectInvisibleHeader() {
        assertNull(receiptPrintAdapter.loadFieldData(404L));
        assertNull(receiptAttachmentAdapter.findProjectId(404L));

        assertEquals("project_outsourcing_receipt", receiptAttachmentAdapter.getObjectCode());
        verify(receiptService, times(2)).getReceipt(404L);
    }

    @Test
    void testReceiptAttachmentAdapterResolvesVisibleProjectThroughScopedService() {
        when(receiptService.getReceipt(32L)).thenReturn(ProjectOutsourcingReceiptDO.builder()
                .id(32L).projectId(104L).build());

        assertEquals("project_outsourcing_receipt", receiptAttachmentAdapter.getObjectCode());
        assertEquals(104L, receiptAttachmentAdapter.findProjectId(32L));
        verify(receiptService).getReceipt(32L);
    }

    @Test
    void testReconciliationPrintAdapterLoadsVisibleHeaderThroughScopedService() {
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 8, 10, 9, 0);
        LocalDateTime reversedAt = LocalDateTime.of(2026, 8, 11, 10, 30);
        ProjectOutsourcingReconciliationDO reconciliation = ProjectOutsourcingReconciliationDO.builder()
                .id(41L)
                .reconciliationNo("OUT-REC-001")
                .orderId(11L)
                .projectId(101L)
                .status("REVERSED")
                .serviceGrossAmount(new BigDecimal("113.0000"))
                .serviceNetAmount(new BigDecimal("100.0000"))
                .serviceTaxAmount(new BigDecimal("13.0000"))
                .companyLossCost(new BigDecimal("5.0000"))
                .vendorLossDeduction(new BigDecimal("3.0000"))
                .adjustmentAmount(new BigDecimal("2.0000"))
                .payableAmount(new BigDecimal("112.0000"))
                .confirmedBy(406L)
                .confirmedAt(confirmedAt)
                .reversedBy(407L)
                .reversedAt(reversedAt)
                .reverseReason("对账冲销")
                .remark("对账备注")
                .build();
        when(reconciliationService.getReconciliation(41L)).thenReturn(reconciliation);

        ProjectPrintFieldData data = reconciliationPrintAdapter.loadFieldData(41L);

        assertEquals("project_outsourcing_reconciliation", reconciliationPrintAdapter.getObjectCode());
        assertEquals(Arrays.asList("id", "reconciliationNo", "orderId", "projectId", "status",
                        "serviceGrossAmount", "serviceNetAmount", "serviceTaxAmount", "companyLossCost",
                        "vendorLossDeduction", "adjustmentAmount", "payableAmount", "confirmedBy", "confirmedAt",
                        "reversedBy", "reversedAt", "reverseReason", "remark"),
                new ArrayList<>(reconciliationPrintAdapter.getFixedFieldCodes()));
        assertFieldData(data, linkedMap(
                "id", 41L,
                "reconciliationNo", "OUT-REC-001",
                "orderId", 11L,
                "projectId", 101L,
                "status", "REVERSED",
                "serviceGrossAmount", new BigDecimal("113.0000"),
                "serviceNetAmount", new BigDecimal("100.0000"),
                "serviceTaxAmount", new BigDecimal("13.0000"),
                "companyLossCost", new BigDecimal("5.0000"),
                "vendorLossDeduction", new BigDecimal("3.0000"),
                "adjustmentAmount", new BigDecimal("2.0000"),
                "payableAmount", new BigDecimal("112.0000"),
                "confirmedBy", 406L,
                "confirmedAt", confirmedAt,
                "reversedBy", 407L,
                "reversedAt", reversedAt,
                "reverseReason", "对账冲销",
                "remark", "对账备注"));
        verify(reconciliationService).getReconciliation(41L);
    }

    @Test
    void testReconciliationAdaptersRejectInvisibleHeader() {
        assertNull(reconciliationPrintAdapter.loadFieldData(404L));
        assertNull(reconciliationAttachmentAdapter.findProjectId(404L));

        assertEquals("project_outsourcing_reconciliation", reconciliationAttachmentAdapter.getObjectCode());
        verify(reconciliationService, times(2)).getReconciliation(404L);
    }

    @Test
    void testReconciliationAttachmentAdapterResolvesVisibleProjectThroughScopedService() {
        when(reconciliationService.getReconciliation(42L)).thenReturn(ProjectOutsourcingReconciliationDO.builder()
                .id(42L).projectId(105L).build());

        assertEquals("project_outsourcing_reconciliation", reconciliationAttachmentAdapter.getObjectCode());
        assertEquals(105L, reconciliationAttachmentAdapter.findProjectId(42L));
        verify(reconciliationService).getReconciliation(42L);
    }

    @Test
    void testDraftHeadersWithNullOptionalFieldsKeepAllPrintFieldOrders() {
        when(orderService.getOrder(51L)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(51L).orderNo("OUT-ORDER-DRAFT").projectId(101L).orderType("PROCESSING")
                .currency("CNY").status("DRAFT").build());
        when(issueService.getIssue(52L)).thenReturn(ProjectOutsourcingIssueDO.builder()
                .id(52L).issueNo("OUT-ISSUE-DRAFT").orderId(51L).projectId(101L).status("DRAFT").build());
        when(receiptService.getReceipt(53L)).thenReturn(ProjectOutsourcingReceiptDO.builder()
                .id(53L).receiptNo("OUT-RECEIPT-DRAFT").orderId(51L).projectId(101L).status("DRAFT").build());
        when(reconciliationService.getReconciliation(54L)).thenReturn(ProjectOutsourcingReconciliationDO.builder()
                .id(54L).reconciliationNo("OUT-REC-DRAFT").orderId(51L).projectId(101L).status("DRAFT").build());

        assertPrintFieldOrders(
                Arrays.asList("id", "orderNo", "projectId", "planApprovalId", "vendorId",
                        "vendorCodeSnapshot", "vendorNameSnapshot", "orderType", "currency", "plannedStartDate",
                        "plannedEndDate", "status", "releasedBy", "releasedAt", "reconciliationTime",
                        "cancelReason", "remark"),
                new ArrayList<>(orderPrintAdapter.getFixedFieldCodes()),
                assertDoesNotThrow(() -> orderPrintAdapter.loadFieldData(51L)));
        assertPrintFieldOrders(
                Arrays.asList("id", "issueNo", "orderId", "projectId", "status", "confirmedBy",
                        "confirmedAt", "reversedBy", "reversedAt", "reverseReason", "remark"),
                new ArrayList<>(issuePrintAdapter.getFixedFieldCodes()),
                assertDoesNotThrow(() -> issuePrintAdapter.loadFieldData(52L)));
        assertPrintFieldOrders(
                Arrays.asList("id", "receiptNo", "orderId", "projectId", "status", "confirmedBy",
                        "confirmedAt", "reversedBy", "reversedAt", "reverseReason", "remark"),
                new ArrayList<>(receiptPrintAdapter.getFixedFieldCodes()),
                assertDoesNotThrow(() -> receiptPrintAdapter.loadFieldData(53L)));
        assertPrintFieldOrders(
                Arrays.asList("id", "reconciliationNo", "orderId", "projectId", "status",
                        "serviceGrossAmount", "serviceNetAmount", "serviceTaxAmount", "companyLossCost",
                        "vendorLossDeduction", "adjustmentAmount", "payableAmount", "confirmedBy", "confirmedAt",
                        "reversedBy", "reversedAt", "reverseReason", "remark"),
                new ArrayList<>(reconciliationPrintAdapter.getFixedFieldCodes()),
                assertDoesNotThrow(() -> reconciliationPrintAdapter.loadFieldData(54L)));
    }

    private void assertPrintFieldOrders(java.util.List<String> expectedFields,
                                        java.util.List<String> declaredFields,
                                        ProjectPrintFieldData data) {
        assertEquals(expectedFields, declaredFields);
        assertEquals(expectedFields, new ArrayList<>(data.getFixedFields().keySet()));
    }

    private void assertFieldData(ProjectPrintFieldData data, Map<String, Object> expectedFixedFields) {
        assertEquals(LinkedHashMap.class, data.getFixedFields().getClass());
        assertEquals(expectedFixedFields, data.getFixedFields());
        assertEquals(new ArrayList<>(expectedFixedFields.keySet()),
                new ArrayList<>(data.getFixedFields().keySet()));
        assertNull(data.getCustomFields());
    }

    private Map<String, Object> linkedMap(Object... keyValues) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            result.put((String) keyValues[i], keyValues[i + 1]);
        }
        return result;
    }

}
