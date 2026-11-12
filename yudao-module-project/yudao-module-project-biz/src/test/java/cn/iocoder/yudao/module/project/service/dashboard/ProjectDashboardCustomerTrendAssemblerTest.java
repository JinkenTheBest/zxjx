package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCustomerTrendRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardCustomerTrendAssemblerTest {

    private final ProjectDashboardCustomerTrendAssembler assembler = new ProjectDashboardCustomerTrendAssembler();

    @Test
    void customerIdentityIsIdEvenWhenDisplayNamesMatch() {
        ProjectDashboardCustomerTrendRespVO result = assembler.buildCustomerTrend(Arrays.asList(
                ProjectBaseDO.builder().id(1L).customerId(11L).customerName("同名展示").build(),
                ProjectBaseDO.builder().id(2L).customerId(12L).customerName("同名展示").build()), Arrays.asList(
                receipt(1L, LocalDate.of(2026, 7, 1), "100", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(2L, LocalDate.of(2026, 7, 1), "50", ProjectApprovalStatusEnum.APPROVED.getStatus())));
        assertEquals(2, result.getTrendList().size());
    }

    @Test
    void testBuildCustomerTrend_groupsByCustomerAndNeverByContractId() {
        ProjectDashboardCustomerTrendRespVO result = assembler.buildCustomerTrend(Arrays.asList(
                project(1L, 9L, "Customer A"),
                project(2L, 10L, "Customer A"),
                project(3L, 9L, "Customer B"),
                project(4L, null, " ")
        ), Arrays.asList(
                receipt(1L, LocalDate.of(2026, 7, 1), "100", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(2L, LocalDate.of(2026, 7, 1), "50", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(3L, LocalDate.of(2026, 7, 1), "70", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(3L, LocalDate.of(2026, 7, 2), "30", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(1L, LocalDate.of(2026, 7, 1), "999", ProjectApprovalStatusEnum.DRAFT.getStatus()),
                receipt(4L, LocalDate.of(2026, 7, 1), "20", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(999L, LocalDate.of(2026, 7, 1), "40", ProjectApprovalStatusEnum.APPROVED.getStatus())
        ));

        assertEquals(5L, result.getApprovedReceiptCount());
        assertDecimal("270", result.getApprovedReceiptAmount());
        assertEquals(4, result.getTrendList().size());

        ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO customerA = result.getTrendList().get(0);
        assertEquals(LocalDate.of(2026, 7, 1), customerA.getReceiptDate());
        assertEquals("Customer A", customerA.getCustomerName());
        assertEquals(2L, customerA.getReceiptCount());
        assertDecimal("150", customerA.getReceiptAmount());

        ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO customerB = result.getTrendList().get(1);
        assertEquals(LocalDate.of(2026, 7, 1), customerB.getReceiptDate());
        assertEquals("Customer B", customerB.getCustomerName());
        assertDecimal("70", customerB.getReceiptAmount());

        ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO unknown = result.getTrendList().get(2);
        assertEquals("unknown", unknown.getCustomerName());
        assertDecimal("20", unknown.getReceiptAmount());
        assertEquals(LocalDate.of(2026, 7, 2), result.getTrendList().get(3).getReceiptDate());
        assertEquals("Customer B", result.getTrendList().get(3).getCustomerName());
        assertDecimal("30", result.getTrendList().get(3).getReceiptAmount());
    }

    private static ProjectBaseDO project(Long id, Long contractId, String customerName) {
        Long customerId = null;
        if ("Customer A".equals(customerName)) customerId = 11L;
        if ("Customer B".equals(customerName)) customerId = 12L;
        return ProjectBaseDO.builder().id(id).contractId(contractId).customerId(customerId).customerName(customerName).build();
    }

    private static ProjectReceiptRecordDO receipt(Long projectId, LocalDate receiptDate, String amount, String status) {
        return ProjectReceiptRecordDO.builder().projectId(projectId).receiptDate(receiptDate)
                .receiptAmount(new BigDecimal(amount)).approvalStatus(status).build();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
