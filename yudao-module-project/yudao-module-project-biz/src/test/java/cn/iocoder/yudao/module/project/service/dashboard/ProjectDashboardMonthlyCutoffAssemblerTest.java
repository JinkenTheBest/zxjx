package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectDashboardMonthlyCutoffAssemblerTest {

    private final ProjectDashboardMonthlyCutoffAssembler assembler = new ProjectDashboardMonthlyCutoffAssembler();

    @Test
    void testResolveDefaultAsOfDate_usesMostRecentElapsedTwentyFifth() {
        assertEquals(LocalDate.of(2026, 6, 25), assembler.resolveDefaultAsOfDate(LocalDate.of(2026, 7, 24)));
        assertEquals(LocalDate.of(2026, 7, 25), assembler.resolveDefaultAsOfDate(LocalDate.of(2026, 7, 25)));
        assertEquals(LocalDate.of(2026, 7, 25), assembler.resolveDefaultAsOfDate(LocalDate.of(2026, 7, 31)));
        assertEquals(LocalDate.of(2025, 12, 25), assembler.resolveDefaultAsOfDate(LocalDate.of(2026, 1, 1)));
    }

    @Test
    void testBuildMonthlyCutoff_usesInclusivePeriodAndLabelsCurrentStateApproximation() {
        ProjectDashboardMonthlyCutoffRespVO result = assembler.buildMonthlyCutoff(Arrays.asList(
                project(LocalDate.of(2026, 6, 25), "500"),
                project(LocalDate.of(2026, 6, 26), "100"),
                project(LocalDate.of(2026, 7, 25), "200"),
                project(LocalDate.of(2026, 7, 26), "300")
        ), Arrays.asList(
                receipt(LocalDate.of(2026, 6, 26), "20", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(LocalDate.of(2026, 7, 25), "30", ProjectApprovalStatusEnum.APPROVED.getStatus()),
                receipt(LocalDate.of(2026, 7, 25), "999", ProjectApprovalStatusEnum.DRAFT.getStatus()),
                receipt(LocalDate.of(2026, 7, 26), "40", ProjectApprovalStatusEnum.APPROVED.getStatus())
        ), LocalDate.of(2026, 7, 25));

        assertEquals(LocalDate.of(2026, 7, 25), result.getAsOfDate());
        assertEquals(LocalDate.of(2026, 6, 26), result.getPeriodStart());
        assertEquals(LocalDate.of(2026, 7, 25), result.getPeriodEnd());
        assertEquals("current_state_approximation", result.getReconstructionMode());
        assertEquals(2L, result.getOrderProjectCount());
        assertDecimal("300", result.getOrderAmount());
        assertEquals(2L, result.getApprovedReceiptCount());
        assertDecimal("50", result.getApprovedReceiptAmount());
    }

    private static ProjectBaseDO project(LocalDate orderDate, String amount) {
        return ProjectBaseDO.builder().orderDate(orderDate).contractAmount(new BigDecimal(amount)).build();
    }

    private static ProjectReceiptRecordDO receipt(LocalDate receiptDate, String amount, String status) {
        return ProjectReceiptRecordDO.builder().receiptDate(receiptDate).receiptAmount(new BigDecimal(amount))
                .approvalStatus(status).build();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
