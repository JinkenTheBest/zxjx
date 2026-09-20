package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCustomerTrendRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardOverdueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProfitRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProgressRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectStatusRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReceiptTrendRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReworkRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardService;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_CODE_UNSUPPORTED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectReportExportServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReportExportServiceImpl projectReportExportService;

    @Mock
    private ProjectDashboardService projectDashboardService;

    @Mock
    private AdminUserApi adminUserApi;

    @Mock
    private DeptApi deptApi;

    @Test
    void testExportReport_workHoursNamesAreBatchedWithoutChangingMetrics() {
        ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO deptHours =
                new ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO().setDeptId(40L)
                        .setWorkHours(new BigDecimal("4.5000")).setReportCount(2L);
        ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO userHours =
                new ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO().setUserId(30L)
                        .setWorkHours(new BigDecimal("2.2500")).setReportCount(1L);
        ProjectDashboardWorkHoursRespVO workHours = new ProjectDashboardWorkHoursRespVO()
                .setProjectWorkHoursList(Collections.singletonList(
                        new ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO().setProjectId(10L)
                                .setProjectCode("XM-10").setProjectName("检修项目")
                                .setWorkHours(new BigDecimal("4.5000")).setReportCount(2L)))
                .setDeptWorkHoursList(Arrays.asList(deptHours, deptHours))
                .setUserWorkHoursList(Arrays.asList(userHours, userHours));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("报工人");
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("生产部门");
        when(projectDashboardService.getWorkHours()).thenReturn(workHours);
        when(adminUserApi.getUserMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, user));
        when(deptApi.getDeptMap(Collections.singletonList(40L)))
                .thenReturn(Collections.singletonMap(40L, dept));

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("work_hours"));

        assertEquals("工时统计.xls", result.getFilename());
        assertEquals("数据", result.getSheetName());
        assertEquals(5, result.getRows().size());
        assertEquals("XM-10", result.getRows().get(0).getProjectCode());
        assertEquals("检修项目", result.getRows().get(0).getProjectName());
        assertEquals("4.5000", result.getRows().get(0).getMetricValue());
        for (int i = 1; i < 5; i++) {
            ProjectReportExportRowRespVO row = result.getRows().get(i);
            assertEquals(i < 3 ? "部门" : "人员", row.getDimension());
            assertEquals(i < 3 ? "生产部门" : "报工人", row.getItemName());
            assertEquals(i < 3 ? "4.5000" : "2.2500", row.getMetricValue());
            assertEquals(i < 3 ? "报工数量: 2" : "报工数量: 1", row.getRemark());
            assertEquals("小时", row.getMetricUnit());
            assertNull(row.getProjectName());
            assertNull(row.getBizDate());
        }
        assertEquals(40L, deptHours.getDeptId());
        assertEquals(30L, userHours.getUserId());
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(adminUserApi, deptApi);
    }

    @Test
    void testExportReport_workHoursEmptyDimensionsDoNotQueryNames() {
        when(projectDashboardService.getWorkHours()).thenReturn(new ProjectDashboardWorkHoursRespVO());

        assertTrue(projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("work_hours")).getRows().isEmpty());

        verifyNoInteractions(adminUserApi, deptApi);
    }

    @Test
    void testExportReport_workHoursUnavailableNamesNeverFallBackToIds() {
        ProjectDashboardWorkHoursRespVO workHours = new ProjectDashboardWorkHoursRespVO()
                .setDeptWorkHoursList(Arrays.asList(
                        new ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO().setDeptId(40L),
                        new ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO()))
                .setUserWorkHoursList(Arrays.asList(
                        new ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO().setUserId(30L),
                        new ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO()));
        when(projectDashboardService.getWorkHours()).thenReturn(workHours);
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.emptyMap());
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.emptyMap());

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("work_hours"));

        assertEquals("名称不可用", result.getRows().get(0).getItemName());
        assertEquals("", result.getRows().get(1).getItemName());
        assertEquals("名称不可用", result.getRows().get(2).getItemName());
        assertEquals("", result.getRows().get(3).getItemName());
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(adminUserApi, deptApi);
    }

    @Test
    void testExportReport_workHoursNameQueryFailurePropagates() {
        when(projectDashboardService.getWorkHours()).thenReturn(new ProjectDashboardWorkHoursRespVO()
                .setDeptWorkHoursList(Collections.singletonList(
                        new ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO().setDeptId(40L))));
        IllegalStateException failure = new IllegalStateException("department query failed");
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("work_hours"))));
    }

    @Test
    void testExportReport_projectStatusBuildsStatusRows() {
        ProjectDashboardProjectStatusRespVO status = new ProjectDashboardProjectStatusRespVO()
                .setTotalProjectCount(5L)
                .setStatusDistributionList(Arrays.asList(
                        new ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO()
                                .setStatus("producing")
                                .setCount(3L),
                        new ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO()
                                .setStatus("completed")
                                .setCount(2L)));
        when(projectDashboardService.getProjectStatus()).thenReturn(status);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("project-status"));

        assertEquals("项目状态.xls", result.getFilename());
        assertEquals("数据", result.getSheetName());
        assertEquals(2, result.getRows().size());

        ProjectReportExportRowRespVO first = result.getRows().get(0);
        assertEquals("项目状态", first.getReportName());
        assertEquals("项目状态", first.getDimension());
        assertEquals("生产中", first.getItemName());
        assertEquals("项目数量", first.getMetricName());
        assertEquals("3", first.getMetricValue());
        assertEquals("项目总数: 5", first.getRemark());

        ProjectReportExportRowRespVO second = result.getRows().get(1);
        assertEquals("已完成", second.getItemName());
        assertEquals("2", second.getMetricValue());
        assertEquals("项目总数: 5", second.getRemark());
        verify(projectDashboardService).getProjectStatus();
    }

    @Test
    void testExportReport_projectRankBuildsProjectProgressRows() {
        ProjectDashboardProjectRankRespVO projectRank = new ProjectDashboardProjectRankRespVO()
                .setRankList(Arrays.asList(
                        new ProjectDashboardProjectRankRespVO.ProjectRankItemRespVO()
                                .setProjectId(11L)
                                .setProjectCode("PJ-011")
                                .setProjectName("Compressor Repair")
                                .setStatus("producing")
                                .setProgressPercent(new BigDecimal("88.5000"))
                                .setPlanFinishDate(LocalDate.of(2026, 7, 10))));
        when(projectDashboardService.getProjectRank()).thenReturn(projectRank);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("project-rank"));

        assertEquals("项目排行.xls", result.getFilename());
        assertEquals(1, result.getRows().size());
        ProjectReportExportRowRespVO row = result.getRows().get(0);
        assertEquals("项目排行", row.getReportName());
        assertEquals("项目", row.getDimension());
        assertEquals("PJ-011", row.getProjectCode());
        assertEquals("Compressor Repair", row.getProjectName());
        assertEquals(LocalDate.of(2026, 7, 10), row.getBizDate());
        assertEquals("进度百分比", row.getMetricName());
        assertEquals("88.5000", row.getMetricValue());
        assertEquals("%", row.getMetricUnit());
        assertEquals("状态: 生产中", row.getRemark());
        verify(projectDashboardService).getProjectRank();
    }

    @Test
    void testExportReport_profitRankBuildsProjectProfitRows() {
        ProjectDashboardProfitRankRespVO profitRank = new ProjectDashboardProfitRankRespVO()
                .setRankList(Arrays.asList(
                        new ProjectDashboardProfitRankRespVO.ProfitRankItemRespVO()
                                .setProjectId(21L)
                                .setProjectCode("PJ-021")
                                .setProjectName("Hydraulic Upgrade")
                                .setContractAmount(new BigDecimal("1000.00"))
                                .setReceivedAmount(new BigDecimal("800.00"))
                                .setTotalCostAmount(new BigDecimal("600.00"))
                                .setProfitAmount(new BigDecimal("400.00"))
                                .setProfitRate(new BigDecimal("0.4000"))));
        when(projectDashboardService.getProfitRank()).thenReturn(profitRank);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("profit-rank"));

        assertEquals("利润排行.xls", result.getFilename());
        assertEquals(1, result.getRows().size());
        ProjectReportExportRowRespVO row = result.getRows().get(0);
        assertEquals("利润排行", row.getReportName());
        assertEquals("项目", row.getDimension());
        assertEquals("PJ-021", row.getProjectCode());
        assertEquals("Hydraulic Upgrade", row.getProjectName());
        assertEquals("利润金额", row.getMetricName());
        assertEquals("400.00", row.getMetricValue());
        assertEquals("元", row.getMetricUnit());
        assertEquals("合同金额: 1000.00, 回款金额: 800.00, 成本金额: 600.00, 利润率: 0.4000",
                row.getRemark());
        verify(projectDashboardService).getProfitRank();
    }

    @Test
    void testExportReport_receiptTrendBuildsDateRows() {
        ProjectDashboardReceiptTrendRespVO receiptTrend = new ProjectDashboardReceiptTrendRespVO()
                .setTotalReceiptAmount(new BigDecimal("500.00"))
                .setTotalReceiptCount(3L)
                .setTrendList(Arrays.asList(
                        new ProjectDashboardReceiptTrendRespVO.ReceiptTrendItemRespVO()
                                .setReceiptDate(LocalDate.of(2026, 7, 1))
                                .setReceiptAmount(new BigDecimal("200.00"))
                                .setReceiptCount(1L),
                        new ProjectDashboardReceiptTrendRespVO.ReceiptTrendItemRespVO()
                                .setReceiptDate(LocalDate.of(2026, 7, 2))
                                .setReceiptAmount(new BigDecimal("300.00"))
                                .setReceiptCount(2L)));
        when(projectDashboardService.getReceiptTrend()).thenReturn(receiptTrend);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("receipt-trend"));

        assertEquals("回款趋势.xls", result.getFilename());
        assertEquals(2, result.getRows().size());

        ProjectReportExportRowRespVO first = result.getRows().get(0);
        assertEquals("回款趋势", first.getReportName());
        assertEquals("日期", first.getDimension());
        assertEquals(LocalDate.of(2026, 7, 1), first.getBizDate());
        assertEquals("回款金额", first.getMetricName());
        assertEquals("200.00", first.getMetricValue());
        assertEquals("元", first.getMetricUnit());
        assertEquals("回款数量: 1, 总回款金额: 500.00, 总回款数量: 3", first.getRemark());

        ProjectReportExportRowRespVO second = result.getRows().get(1);
        assertEquals(LocalDate.of(2026, 7, 2), second.getBizDate());
        assertEquals("300.00", second.getMetricValue());
        assertEquals("回款数量: 2, 总回款金额: 500.00, 总回款数量: 3", second.getRemark());
        verify(projectDashboardService).getReceiptTrend();
    }

    @Test
    void testExportReport_warningListBuildsInventoryWarningRows() {
        ProjectDashboardWarningListRespVO warningList = new ProjectDashboardWarningListRespVO()
                .setWarningList(Arrays.asList(
                        new ProjectDashboardWarningListRespVO.WarningMaterialRespVO()
                                .setMaterialId(1001L)
                                .setMaterialCode("MAT-LOW")
                                .setMaterialName("Bearing")
                                .setSpecModel("6205")
                                .setUnit("pcs")
                                .setWarningLevel("high")
                                .setWarningReason("available_stock_below_safe_stock")
                                .setSafeStock(new BigDecimal("10.0000"))
                                .setCurrentStock(new BigDecimal("5.0000"))
                                .setAvailableStock(new BigDecimal("3.0000"))
                                .setStockGap(new BigDecimal("7.0000")),
                        new ProjectDashboardWarningListRespVO.WarningMaterialRespVO()
                                .setMaterialId(1002L)
                                .setMaterialCode("MAT-AI")
                                .setMaterialName("Seal")
                                .setSpecModel("A-10")
                                .setUnit("pcs")
                                .setWarningLevel("medium")
                                .setWarningReason("available_stock_near_safe_stock")
                                .setSafeStock(new BigDecimal("10.0000"))
                                .setCurrentStock(new BigDecimal("20.0000"))
                                .setAvailableStock(new BigDecimal("20.0000"))
                                .setStockGap(BigDecimal.ZERO)));
        when(projectDashboardService.getWarningList()).thenReturn(warningList);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("warning-list"));

        assertEquals("库存预警.xls", result.getFilename());
        assertEquals("数据", result.getSheetName());
        assertEquals(2, result.getRows().size());

        ProjectReportExportRowRespVO first = result.getRows().get(0);
        assertEquals("库存预警", first.getReportName());
        assertEquals("物料", first.getDimension());
        assertEquals("MAT-LOW Bearing", first.getItemName());
        assertEquals("库存缺口", first.getMetricName());
        assertEquals("7.0000", first.getMetricValue());
        assertEquals("pcs", first.getMetricUnit());
        assertEquals("预警等级: 高, 原因: 可用库存低于安全库存, 当前库存: 5.0000, 可用库存: 3.0000, 安全库存: 10.0000, 规格: 6205",
                first.getRemark());

        ProjectReportExportRowRespVO second = result.getRows().get(1);
        assertEquals("MAT-AI Seal", second.getItemName());
        assertEquals("0", second.getMetricValue());
        assertEquals("预警等级: 中, 原因: 可用库存接近安全库存, 当前库存: 20.0000, 可用库存: 20.0000, 安全库存: 10.0000, 规格: A-10",
                second.getRemark());
        verify(projectDashboardService).getWarningList();
    }

    @Test
    void testExportReport_costStructureBuildsCostAndSourceTypeRows() {
        ProjectDashboardCostStructureRespVO costStructure = new ProjectDashboardCostStructureRespVO()
                .setCostTypeStructureList(Arrays.asList(
                        new ProjectDashboardCostStructureRespVO.CostStructureItemRespVO()
                                .setStructureType("labor")
                                .setAmount(new BigDecimal("150.00"))
                                .setLedgerCount(2L),
                        new ProjectDashboardCostStructureRespVO.CostStructureItemRespVO()
                                .setStructureType("material")
                                .setAmount(new BigDecimal("80.00"))
                                .setLedgerCount(1L)))
                .setSourceTypeStructureList(Arrays.asList(
                        new ProjectDashboardCostStructureRespVO.CostStructureItemRespVO()
                                .setStructureType("cost_apply")
                                .setAmount(new BigDecimal("150.00"))
                                .setLedgerCount(2L),
                        new ProjectDashboardCostStructureRespVO.CostStructureItemRespVO()
                                .setStructureType("material_requisition")
                                .setAmount(new BigDecimal("80.00"))
                                .setLedgerCount(1L)));
        when(projectDashboardService.getCostStructure()).thenReturn(costStructure);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("cost-structure"));

        assertEquals("成本结构.xls", result.getFilename());
        assertEquals("数据", result.getSheetName());
        assertEquals(4, result.getRows().size());

        ProjectReportExportRowRespVO costTypeRow = result.getRows().get(0);
        assertEquals("成本结构", costTypeRow.getReportName());
        assertEquals("成本类型", costTypeRow.getDimension());
        assertEquals("labor", costTypeRow.getItemName());
        assertEquals("成本金额", costTypeRow.getMetricName());
        assertEquals("150.00", costTypeRow.getMetricValue());
        assertEquals("元", costTypeRow.getMetricUnit());
        assertEquals("台账数量: 2", costTypeRow.getRemark());

        ProjectReportExportRowRespVO sourceTypeRow = result.getRows().get(2);
        assertEquals("来源类型", sourceTypeRow.getDimension());
        assertEquals("cost_apply", sourceTypeRow.getItemName());
        assertEquals("150.00", sourceTypeRow.getMetricValue());
        assertEquals("台账数量: 2", sourceTypeRow.getRemark());
        verify(projectDashboardService).getCostStructure();
    }

    @Test
    void testExportReport_expenseBuildsProjectAndCostTypeRows() {
        ProjectDashboardExpenseRespVO expense = new ProjectDashboardExpenseRespVO()
                .setProjectExpenseList(Arrays.asList(
                        new ProjectDashboardExpenseRespVO.ProjectExpenseRespVO()
                                .setProjectId(1L)
                                .setProjectCode("PJ-001")
                                .setProjectName("Pump Station Repair")
                                .setAmount(new BigDecimal("150.00"))
                                .setApplyCount(2L)))
                .setCostTypeExpenseList(Arrays.asList(
                        new ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO()
                                .setCostType("labor")
                                .setAmount(new BigDecimal("300.00"))
                                .setApplyCount(3L)));
        when(projectDashboardService.getExpense()).thenReturn(expense);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("expense"));

        assertEquals("费用统计.xls", result.getFilename());
        assertEquals("数据", result.getSheetName());
        assertEquals(2, result.getRows().size());

        ProjectReportExportRowRespVO projectRow = result.getRows().get(0);
        assertEquals("费用统计", projectRow.getReportName());
        assertEquals("项目", projectRow.getDimension());
        assertEquals("PJ-001", projectRow.getProjectCode());
        assertEquals("Pump Station Repair", projectRow.getProjectName());
        assertEquals("费用金额", projectRow.getMetricName());
        assertEquals("150.00", projectRow.getMetricValue());
        assertEquals("元", projectRow.getMetricUnit());
        assertEquals("申请单数量: 2", projectRow.getRemark());

        ProjectReportExportRowRespVO typeRow = result.getRows().get(1);
        assertEquals("费用类型", typeRow.getDimension());
        assertEquals("labor", typeRow.getItemName());
        assertEquals("300.00", typeRow.getMetricValue());
        assertEquals("申请单数量: 3", typeRow.getRemark());
        verify(projectDashboardService).getExpense();
    }

    @Test
    void testExportReport_overdueProjectsBuildsRows() {
        ProjectDashboardOverdueRespVO overdue = new ProjectDashboardOverdueRespVO()
                .setOverdueProjectList(Arrays.asList(
                        new ProjectDashboardOverdueRespVO.OverdueProjectRespVO()
                                .setProjectId(10L)
                                .setProjectCode("PJ-010")
                                .setProjectName("Conveyor Emergency Repair")
                                .setStatus("producing")
                                .setProgressPercent(new BigDecimal("60.0000"))
                                .setPlanFinishDate(LocalDate.of(2026, 7, 1))
                                .setOverdueDays(3L)));
        when(projectDashboardService.getOverdueProjects()).thenReturn(overdue);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("overdue_projects"));

        assertEquals("逾期项目.xls", result.getFilename());
        assertEquals(1, result.getRows().size());
        ProjectReportExportRowRespVO row = result.getRows().get(0);
        assertEquals("逾期项目", row.getReportName());
        assertEquals("项目", row.getDimension());
        assertEquals("PJ-010", row.getProjectCode());
        assertEquals("Conveyor Emergency Repair", row.getProjectName());
        assertEquals("逾期天数", row.getMetricName());
        assertEquals("3", row.getMetricValue());
        assertEquals("天", row.getMetricUnit());
        assertEquals(LocalDate.of(2026, 7, 1), row.getBizDate());
        assertEquals("状态: 生产中, 进度: 60.0000", row.getRemark());
        verify(projectDashboardService).getOverdueProjects();
    }

    @Test
    void testExportReport_reworkStatsBuildsProjectRows() {
        ProjectDashboardReworkRespVO rework = new ProjectDashboardReworkRespVO()
                .setAcceptedProjectCount(3L)
                .setReworkedProjectCount(2L)
                .setReworkRate(new BigDecimal("0.6667"))
                .setInitialAcceptanceCount(4L)
                .setInitialBatchQty(new BigDecimal("30"))
                .setQualifiedQty(new BigDecimal("20"))
                .setUnqualifiedQty(new BigDecimal("10"))
                .setUnqualifiedQtyRate(new BigDecimal("0.3333"))
                .setReworkRecordCount(2L)
                .setActiveReworkRecordCount(1L)
                .setCompletedReworkCount(1L)
                .setMaxRoundNo(2)
                .setReworkCostAmount(new BigDecimal("15"))
                .setProjectReworkList(Arrays.asList(new ProjectDashboardReworkRespVO.ProjectReworkRespVO()
                        .setProjectId(3L).setProjectCode("PJ-003").setProjectName("Repair")
                        .setReworkRecordCount(2L).setMaxRoundNo(2)
                        .setInitialUnqualifiedQty(new BigDecimal("10"))
                        .setReworkCostAmount(new BigDecimal("15"))
                        .setLatestStatus("pending_recheck")))
                .setStatusList(Arrays.asList(new ProjectDashboardReworkRespVO.StatusRespVO()
                        .setStatus("pending_recheck").setReworkRecordCount(1L)
                        .setReworkCostAmount(new BigDecimal("5"))));
        when(projectDashboardService.getReworkStats()).thenReturn(rework);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("rework-stats"));

        assertEquals("返工统计.xls", result.getFilename());
        assertEquals(3, result.getRows().size());
        ProjectReportExportRowRespVO summaryRow = result.getRows().get(0);
        assertEquals("汇总", summaryRow.getDimension());
        assertEquals("返工项目率", summaryRow.getMetricName());
        assertEquals("0.6667", summaryRow.getMetricValue());
        assertEquals("已初验项目: 3, 返工项目: 2, 初验记录: 4, 初验批次数量: 30, 合格数量: 20, 不合格数量: 10, 不合格数量率: 0.3333, 返工记录: 2, 活跃返工: 1, 完成返工: 1, 最大轮次: 2, 返工成本: 15",
                summaryRow.getRemark());
        ProjectReportExportRowRespVO row = result.getRows().get(1);
        assertEquals("项目", row.getDimension());
        assertEquals("PJ-003", row.getProjectCode());
        assertEquals("返工成本", row.getMetricName());
        assertEquals("15", row.getMetricValue());
        assertEquals("返工轮次: 2, 最大轮次: 2, 初验不合格数量: 10, 最新状态: 待复验, 返工项目率: 0.6667",
                row.getRemark());
        ProjectReportExportRowRespVO statusRow = result.getRows().get(2);
        assertEquals("返工状态", statusRow.getDimension());
        assertEquals("待复验", statusRow.getItemName());
        assertEquals("返工记录数", statusRow.getMetricName());
        assertEquals("1", statusRow.getMetricValue());
        assertEquals("返工成本: 5", statusRow.getRemark());
        verify(projectDashboardService).getReworkStats();
    }

    @Test
    void testExportReport_capacityStatsBuildsProcessRows() {
        ProjectDashboardCapacityRespVO capacity = new ProjectDashboardCapacityRespVO()
                .setProcessList(Arrays.asList(new ProjectDashboardCapacityRespVO.ProcessCapacityRespVO()
                        .setProcessCode("WELD").setProcessName("Welding")
                        .setTaskCount(2L).setFinishedTaskCount(1L)
                        .setReportCount(3L).setWorkHours(new BigDecimal("12"))));
        when(projectDashboardService.getCapacityStats()).thenReturn(capacity);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("capacity-stats"));

        assertEquals("产能统计.xls", result.getFilename());
        assertEquals(1, result.getRows().size());
        ProjectReportExportRowRespVO row = result.getRows().get(0);
        assertEquals("工序", row.getDimension());
        assertEquals("WELD Welding", row.getItemName());
        assertEquals("工时", row.getMetricName());
        assertEquals("12", row.getMetricValue());
        assertEquals("任务数量: 2, 完工任务数量: 1, 报工数量: 3", row.getRemark());
        verify(projectDashboardService).getCapacityStats();
    }

    @Test
    void testExportReport_customerTrendBuildsDateCustomerRows() {
        ProjectDashboardCustomerTrendRespVO trend = new ProjectDashboardCustomerTrendRespVO()
                .setTrendList(Arrays.asList(new ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO()
                        .setReceiptDate(LocalDate.of(2026, 7, 1)).setCustomerName("Customer A")
                        .setReceiptAmount(new BigDecimal("150")).setReceiptCount(2L)));
        when(projectDashboardService.getCustomerTrend()).thenReturn(trend);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("customer-trend"));

        assertEquals("客户趋势.xls", result.getFilename());
        assertEquals(1, result.getRows().size());
        ProjectReportExportRowRespVO row = result.getRows().get(0);
        assertEquals("客户/日期", row.getDimension());
        assertEquals(LocalDate.of(2026, 7, 1), row.getBizDate());
        assertEquals("Customer A", row.getItemName());
        assertEquals("回款金额", row.getMetricName());
        assertEquals("150", row.getMetricValue());
        assertEquals("回款数量: 2", row.getRemark());
        verify(projectDashboardService).getCustomerTrend();
    }

    @Test
    void testExportReport_monthlyCutoffPassesAsOfDate() {
        LocalDate asOfDate = LocalDate.of(2026, 7, 25);
        ProjectDashboardMonthlyCutoffRespVO cutoff = new ProjectDashboardMonthlyCutoffRespVO()
                .setAsOfDate(asOfDate).setPeriodStart(LocalDate.of(2026, 6, 26)).setPeriodEnd(asOfDate)
                .setReconstructionMode("current_state_approximation")
                .setOrderProjectCount(2L).setOrderAmount(new BigDecimal("300"))
                .setApprovedReceiptCount(2L).setApprovedReceiptAmount(new BigDecimal("50"));
        when(projectDashboardService.getMonthlyCutoff(eq(asOfDate))).thenReturn(cutoff);

        ProjectReportExportResult result = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("monthly-cutoff").setAsOfDate(asOfDate));

        assertEquals("月度25日快照.xls", result.getFilename());
        assertEquals(3, result.getRows().size());
        assertEquals("订单项目数", result.getRows().get(0).getMetricName());
        assertEquals("2", result.getRows().get(0).getMetricValue());
        assertEquals(asOfDate, result.getRows().get(0).getBizDate());
        assertEquals("已审批回款金额", result.getRows().get(1).getMetricName());
        assertEquals("50", result.getRows().get(1).getMetricValue());
        assertEquals("期间: 2026-06-26 至 2026-07-25, 模式: 按当前状态近似重建",
                result.getRows().get(1).getRemark());
        assertEquals("已审批回款笔数", result.getRows().get(2).getMetricName());
        assertEquals("2", result.getRows().get(2).getMetricValue());
        verify(projectDashboardService).getMonthlyCutoff(eq(asOfDate));
    }

    @Test
    void testExportReport_unsupportedReportCodeFailsLoudly() {
        assertServiceException(() -> projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("unknown")), REPORT_CODE_UNSUPPORTED);
    }

    @Test
    void testExportReport_projectProgressUsesEveryDefinedStatusNameAndKeepsBusinessText() {
        List<ProjectDashboardProgressRespVO.StatusDistributionRespVO> statuses =
                Arrays.stream(ProjectMainStatusEnum.values()).map(status ->
                        new ProjectDashboardProgressRespVO.StatusDistributionRespVO()
                                .setStatus(status.getStatus()).setCount(1L)).collect(Collectors.toList());
        when(projectDashboardService.getProjectProgress()).thenReturn(new ProjectDashboardProgressRespVO()
                .setProgressBuckets(Collections.singletonList(new ProjectDashboardProgressRespVO.ProgressBucketRespVO()
                        .setLabel("25-50").setCount(2L)))
                .setStatusDistribution(statuses)
                .setProjectProgressList(Collections.singletonList(
                        new ProjectDashboardProgressRespVO.ProjectProgressItemRespVO()
                                .setProjectName("producing Pump").setStatus("producing")
                                .setProgressPercent(new BigDecimal("42.5000")))));

        List<ProjectReportExportRowRespVO> rows = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("project_progress")).getRows();

        assertEquals("25-50", rows.get(0).getItemName());
        assertEquals("2", rows.get(0).getMetricValue());
        for (int i = 0; i < ProjectMainStatusEnum.values().length; i++) {
            assertEquals(ProjectMainStatusEnum.values()[i].getName(), rows.get(i + 1).getItemName());
            assertEquals("1", rows.get(i + 1).getMetricValue());
        }
        ProjectReportExportRowRespVO project = rows.get(rows.size() - 1);
        assertEquals("producing Pump", project.getProjectName());
        assertEquals("42.5000", project.getMetricValue());
        assertEquals("状态: 生产中", project.getRemark());
    }

    @Test
    void testExportReport_reworkUsesEveryDefinedStatusName() {
        when(projectDashboardService.getReworkStats()).thenReturn(new ProjectDashboardReworkRespVO()
                .setStatusList(Arrays.stream(ProjectReworkStatusEnum.values()).map(status ->
                        new ProjectDashboardReworkRespVO.StatusRespVO().setStatus(status.getStatus())
                                .setReworkRecordCount(1L)).collect(Collectors.toList())));

        List<ProjectReportExportRowRespVO> rows = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("rework_stats")).getRows();

        assertEquals(ProjectReworkStatusEnum.values().length + 1, rows.size());
        for (int i = 0; i < ProjectReworkStatusEnum.values().length; i++) {
            assertEquals(ProjectReworkStatusEnum.values()[i].getName(), rows.get(i + 1).getItemName());
            assertEquals("1", rows.get(i + 1).getMetricValue());
        }
    }

    @Test
    void testExportReport_unknownAndAbsentStatusesAreExplicitWithoutExposingCodes() {
        when(projectDashboardService.getProjectStatus()).thenReturn(new ProjectDashboardProjectStatusRespVO()
                .setStatusDistributionList(Arrays.asList(
                        new ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO().setStatus("future_status"),
                        new ProjectDashboardProjectStatusRespVO.StatusDistributionRespVO())));
        when(projectDashboardService.getReworkStats()).thenReturn(new ProjectDashboardReworkRespVO()
                .setStatusList(Arrays.asList(new ProjectDashboardReworkRespVO.StatusRespVO().setStatus("future_status"),
                        new ProjectDashboardReworkRespVO.StatusRespVO())));

        List<ProjectReportExportRowRespVO> projects = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("project_status")).getRows();
        List<ProjectReportExportRowRespVO> reworks = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("rework_stats")).getRows();

        assertEquals("未知状态", projects.get(0).getItemName());
        assertEquals("", projects.get(1).getItemName());
        assertEquals("未知状态", reworks.get(1).getItemName());
        assertEquals("", reworks.get(2).getItemName());
    }

    @Test
    void testExportReport_unknownWarningAndReconstructionModeDoNotAlterFreeText() {
        when(projectDashboardService.getWarningList()).thenReturn(new ProjectDashboardWarningListRespVO()
                .setWarningList(Arrays.asList(new ProjectDashboardWarningListRespVO.WarningMaterialRespVO()
                                .setWarningLevel("future_level").setWarningReason("future_reason")
                                .setSpecModel("high future_reason"),
                        new ProjectDashboardWarningListRespVO.WarningMaterialRespVO())));
        when(projectDashboardService.getMonthlyCutoff(null)).thenReturn(new ProjectDashboardMonthlyCutoffRespVO()
                .setReconstructionMode("future_mode"));

        List<ProjectReportExportRowRespVO> warnings = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("warning_list")).getRows();
        List<ProjectReportExportRowRespVO> cutoff = projectReportExportService.exportReport(
                new ProjectReportExportReqVO().setReportCode("monthly_cutoff")).getRows();

        assertEquals("预警等级: 未知等级, 原因: 未知原因, 当前库存: , 可用库存: , 安全库存: , 规格: high future_reason",
                warnings.get(0).getRemark());
        assertEquals("预警等级: , 原因: , 当前库存: , 可用库存: , 安全库存: , 规格: ", warnings.get(1).getRemark());
        assertTrue(cutoff.get(1).getRemark().endsWith("模式: 未知模式"));
    }

}
