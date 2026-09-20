package cn.iocoder.yudao.module.project.controller.admin.dashboard;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardAiInsightsRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCustomerTrendRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMaterialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardOverdueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProfitRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProgressRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectStatusRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReceiptTrendRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReworkRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardSummaryRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectDashboardControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDashboardController projectDashboardController;

    @Mock
    private ProjectDashboardService projectDashboardService;

    @Test
    void testGetSummary_usesLoginUser() {
        Long loginUserId = 10L;
        ProjectDashboardSummaryRespVO summary = new ProjectDashboardSummaryRespVO();
        summary.setProjectCount(8L);
        when(projectDashboardService.getSummary(eq(loginUserId))).thenReturn(summary);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectDashboardSummaryRespVO> result = projectDashboardController.getSummary();

            assertTrue(result.isSuccess());
            assertEquals(8L, result.getData().getProjectCount());
            verify(projectDashboardService).getSummary(eq(loginUserId));
        }
    }

    @Test
    void testGetProjectProgress() {
        ProjectDashboardProgressRespVO progress = new ProjectDashboardProgressRespVO();
        progress.setProjectProgressList(java.util.Collections.singletonList(
                new ProjectDashboardProgressRespVO.ProjectProgressItemRespVO()
                        .setProjectId(10L)
                        .setProjectCode("PJ-001")));
        when(projectDashboardService.getProjectProgress()).thenReturn(progress);

        CommonResult<ProjectDashboardProgressRespVO> result = projectDashboardController.getProjectProgress();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getProjectProgressList().size());
        assertEquals("PJ-001", result.getData().getProjectProgressList().get(0).getProjectCode());
        verify(projectDashboardService).getProjectProgress();
    }

    @Test
    void testGetProjectStatus() {
        ProjectDashboardProjectStatusRespVO status = new ProjectDashboardProjectStatusRespVO();
        status.setTotalProjectCount(3L);
        status.setStatusDistributionList(java.util.Collections.singletonList(
                new ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO()
                        .setStatus("in_progress")
                        .setCount(2L)));
        when(projectDashboardService.getProjectStatus()).thenReturn(status);

        CommonResult<ProjectDashboardProjectStatusRespVO> result = projectDashboardController.getProjectStatus();

        assertTrue(result.isSuccess());
        assertEquals(3L, result.getData().getTotalProjectCount());
        assertEquals("in_progress", result.getData().getStatusDistributionList().get(0).getStatus());
        verify(projectDashboardService).getProjectStatus();
    }

    @Test
    void testGetProjectRank() {
        ProjectDashboardProjectRankRespVO rank = new ProjectDashboardProjectRankRespVO();
        rank.setRankList(java.util.Collections.singletonList(
                new ProjectDashboardProjectRankRespVO.ProjectRankItemRespVO()
                        .setProjectId(10L)
                        .setProjectCode("PJ-001")));
        when(projectDashboardService.getProjectRank()).thenReturn(rank);

        CommonResult<ProjectDashboardProjectRankRespVO> result = projectDashboardController.getProjectRank();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getRankList().size());
        assertEquals("PJ-001", result.getData().getRankList().get(0).getProjectCode());
        verify(projectDashboardService).getProjectRank();
    }

    @Test
    void testGetProfitRank() {
        ProjectDashboardProfitRankRespVO rank = new ProjectDashboardProfitRankRespVO();
        rank.setRankList(java.util.Collections.singletonList(
                new ProjectDashboardProfitRankRespVO.ProfitRankItemRespVO()
                        .setProjectId(10L)
                        .setProfitAmount(new java.math.BigDecimal("120.00"))));
        when(projectDashboardService.getProfitRank()).thenReturn(rank);

        CommonResult<ProjectDashboardProfitRankRespVO> result = projectDashboardController.getProfitRank();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getRankList().size());
        assertEquals(10L, result.getData().getRankList().get(0).getProjectId());
        verify(projectDashboardService).getProfitRank();
    }

    @Test
    void testGetCostStructure() {
        ProjectDashboardCostStructureRespVO costStructure = new ProjectDashboardCostStructureRespVO();
        costStructure.setCostTypeStructureList(java.util.Collections.singletonList(
                new ProjectDashboardCostStructureRespVO.CostStructureItemRespVO()
                        .setStructureType("labor")
                        .setAmount(new java.math.BigDecimal("150.00"))
                        .setLedgerCount(2L)));
        when(projectDashboardService.getCostStructure()).thenReturn(costStructure);

        CommonResult<ProjectDashboardCostStructureRespVO> result = projectDashboardController.getCostStructure();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getCostTypeStructureList().size());
        assertEquals("labor", result.getData().getCostTypeStructureList().get(0).getStructureType());
        verify(projectDashboardService).getCostStructure();
    }

    @Test
    void testGetReceiptTrend() {
        ProjectDashboardReceiptTrendRespVO trend = new ProjectDashboardReceiptTrendRespVO();
        trend.setTrendList(java.util.Collections.singletonList(
                new ProjectDashboardReceiptTrendRespVO.ReceiptTrendItemRespVO()
                        .setReceiptDate(java.time.LocalDate.of(2026, 7, 1))
                        .setReceiptAmount(new java.math.BigDecimal("120.00"))
                        .setReceiptCount(2L)));
        when(projectDashboardService.getReceiptTrend()).thenReturn(trend);

        CommonResult<ProjectDashboardReceiptTrendRespVO> result = projectDashboardController.getReceiptTrend();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getTrendList().size());
        assertEquals(new java.math.BigDecimal("120.00"), result.getData().getTrendList().get(0).getReceiptAmount());
        verify(projectDashboardService).getReceiptTrend();
    }

    @Test
    void testGetWarningList() {
        ProjectDashboardWarningListRespVO warningList = new ProjectDashboardWarningListRespVO();
        warningList.setWarningList(java.util.Collections.singletonList(
                new ProjectDashboardWarningListRespVO.WarningMaterialRespVO()
                        .setMaterialId(1001L)
                        .setWarningLevel("high")));
        when(projectDashboardService.getWarningList()).thenReturn(warningList);

        CommonResult<ProjectDashboardWarningListRespVO> result = projectDashboardController.getWarningList();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getWarningList().size());
        assertEquals(1001L, result.getData().getWarningList().get(0).getMaterialId());
        assertEquals("high", result.getData().getWarningList().get(0).getWarningLevel());
        verify(projectDashboardService).getWarningList();
    }

    @Test
    void testGetWorkHours() {
        ProjectDashboardWorkHoursRespVO workHours = new ProjectDashboardWorkHoursRespVO();
        workHours.setProjectWorkHoursList(java.util.Collections.singletonList(
                new ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO()
                        .setProjectId(10L)
                        .setWorkHours(new java.math.BigDecimal("4.5000"))));
        when(projectDashboardService.getWorkHours()).thenReturn(workHours);

        CommonResult<ProjectDashboardWorkHoursRespVO> result = projectDashboardController.getWorkHours();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getProjectWorkHoursList().size());
        assertEquals(10L, result.getData().getProjectWorkHoursList().get(0).getProjectId());
        verify(projectDashboardService).getWorkHours();
    }

    @Test
    void testGetMaterial() {
        ProjectDashboardMaterialRespVO material = new ProjectDashboardMaterialRespVO();
        material.setMaterialList(java.util.Collections.singletonList(
                new ProjectDashboardMaterialRespVO.MaterialRespVO()
                        .setMaterialId(1000L)
                        .setAmount(new java.math.BigDecimal("50.00"))));
        when(projectDashboardService.getMaterial()).thenReturn(material);

        CommonResult<ProjectDashboardMaterialRespVO> result = projectDashboardController.getMaterial();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getMaterialList().size());
        assertEquals(1000L, result.getData().getMaterialList().get(0).getMaterialId());
        verify(projectDashboardService).getMaterial();
    }

    @Test
    void testGetExpense() {
        ProjectDashboardExpenseRespVO expense = new ProjectDashboardExpenseRespVO();
        expense.setCostTypeExpenseList(java.util.Collections.singletonList(
                new ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO()
                        .setCostType("labor")
                        .setAmount(new java.math.BigDecimal("300.00"))));
        when(projectDashboardService.getExpense()).thenReturn(expense);

        CommonResult<ProjectDashboardExpenseRespVO> result = projectDashboardController.getExpense();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getCostTypeExpenseList().size());
        assertEquals("labor", result.getData().getCostTypeExpenseList().get(0).getCostType());
        verify(projectDashboardService).getExpense();
    }

    @Test
    void testGetOverdueProjects() {
        ProjectDashboardOverdueRespVO overdue = new ProjectDashboardOverdueRespVO();
        overdue.setOverdueProjectList(java.util.Collections.singletonList(
                new ProjectDashboardOverdueRespVO.OverdueProjectRespVO()
                        .setProjectId(10L)
                        .setOverdueDays(3L)));
        when(projectDashboardService.getOverdueProjects()).thenReturn(overdue);

        CommonResult<ProjectDashboardOverdueRespVO> result = projectDashboardController.getOverdueProjects();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getOverdueProjectList().size());
        assertEquals(10L, result.getData().getOverdueProjectList().get(0).getProjectId());
        verify(projectDashboardService).getOverdueProjects();
    }

    @Test
    void testGetAiInsights() {
        ProjectDashboardAiInsightsRespVO aiInsights = new ProjectDashboardAiInsightsRespVO();
        aiInsights.setInsightList(java.util.Collections.singletonList(
                new ProjectDashboardAiInsightsRespVO.AiInsightRespVO()
                        .setResultId(10L)
                        .setRiskLevel("high")));
        when(projectDashboardService.getAiInsights()).thenReturn(aiInsights);

        CommonResult<ProjectDashboardAiInsightsRespVO> result = projectDashboardController.getAiInsights();

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getInsightList().size());
        assertEquals("high", result.getData().getInsightList().get(0).getRiskLevel());
        verify(projectDashboardService).getAiInsights();
    }

    @Test
    void testGetReworkStats() {
        ProjectDashboardReworkRespVO expected = new ProjectDashboardReworkRespVO().setReworkRecordCount(3L);
        when(projectDashboardService.getReworkStats()).thenReturn(expected);

        CommonResult<ProjectDashboardReworkRespVO> result = projectDashboardController.getReworkStats();

        assertTrue(result.isSuccess());
        assertEquals(3L, result.getData().getReworkRecordCount());
        verify(projectDashboardService).getReworkStats();
    }

    @Test
    void testGetCapacityStats() {
        ProjectDashboardCapacityRespVO expected = new ProjectDashboardCapacityRespVO().setTaskCount(4L);
        when(projectDashboardService.getCapacityStats()).thenReturn(expected);

        CommonResult<ProjectDashboardCapacityRespVO> result = projectDashboardController.getCapacityStats();

        assertTrue(result.isSuccess());
        assertEquals(4L, result.getData().getTaskCount());
        verify(projectDashboardService).getCapacityStats();
    }

    @Test
    void testGetCustomerTrend() {
        ProjectDashboardCustomerTrendRespVO expected =
                new ProjectDashboardCustomerTrendRespVO().setApprovedReceiptCount(5L);
        when(projectDashboardService.getCustomerTrend()).thenReturn(expected);

        CommonResult<ProjectDashboardCustomerTrendRespVO> result = projectDashboardController.getCustomerTrend();

        assertTrue(result.isSuccess());
        assertEquals(5L, result.getData().getApprovedReceiptCount());
        verify(projectDashboardService).getCustomerTrend();
    }

    @Test
    void testGetMonthlyCutoff_passesExplicitAsOfDate() {
        LocalDate asOfDate = LocalDate.of(2026, 7, 25);
        ProjectDashboardMonthlyCutoffRespVO expected =
                new ProjectDashboardMonthlyCutoffRespVO().setAsOfDate(asOfDate);
        when(projectDashboardService.getMonthlyCutoff(eq(asOfDate))).thenReturn(expected);

        CommonResult<ProjectDashboardMonthlyCutoffRespVO> result =
                projectDashboardController.getMonthlyCutoff(asOfDate);

        assertTrue(result.isSuccess());
        assertEquals(asOfDate, result.getData().getAsOfDate());
        verify(projectDashboardService).getMonthlyCutoff(eq(asOfDate));
    }

}
