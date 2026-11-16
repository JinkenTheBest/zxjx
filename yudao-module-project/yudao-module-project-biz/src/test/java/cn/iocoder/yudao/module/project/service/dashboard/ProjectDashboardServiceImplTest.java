package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardAiInsightsRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMaterialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardOverdueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProfitRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProgressRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectStatusRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReceiptTrendRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardSummaryRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectDashboardServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDashboardServiceImpl projectDashboardService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Mock
    private ProjectWorkReportQuantityService quantityService;
    @Mock
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Mock
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Mock
    private ProjectDashboardMaterialCostService materialCostService;
    @Mock
    private ProjectMaterialMapper projectMaterialMapper;
    @Mock
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Mock
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Mock
    private ProjectApprovalCenterService projectApprovalCenterService;

    @Test
    void testGetSummary_buildsDashboardCardsFromCurrentFacts() {
        Long userId = 10L;
        LocalDate today = LocalDate.now();
        when(projectBaseMapper.selectListForDashboardSummary()).thenReturn(Arrays.asList(
                project(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), "100.00", "30.00", "40.00",
                        "60.00", "0.6000", "50.0000", today.minusDays(1)),
                project(ProjectProcessStatusEnum.FINISHED.getStatus(), "200.00", "80.00", "90.00",
                        "110.00", "0.5500", "100.0000", today.minusDays(2)),
                project("draft", null, null, null, null, null, null, today.plusDays(3))
        ));
        when(projectProcessTaskMapper.selectListForDashboardSummary()).thenReturn(Arrays.asList(
                processTask(ProjectProcessStatusEnum.PENDING.getStatus()),
                processTask(ProjectProcessStatusEnum.IN_PROGRESS.getStatus()),
                processTask(ProjectProcessStatusEnum.FINISHED.getStatus())
        ));
        when(projectWorkReportMapper.selectCountByReportDateAndStatus(eq(today),
                eq(ProjectWorkReportStatusEnum.NORMAL.getStatus()))).thenReturn(4L);
        when(projectApprovalCenterService.getTodoTaskPage(eq(userId), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageResult<ProjectApprovalTaskRespVO>(Collections.emptyList(), 7L));

        ProjectDashboardSummaryRespVO result = projectDashboardService.getSummary(userId);

        assertEquals(3L, result.getProjectCount());
        assertEquals(1L, result.getInProgressProjectCount());
        assertEquals(1L, result.getFinishedProjectCount());
        assertEquals(1L, result.getOverdueProjectCount());
        assertEquals(3L, result.getProcessTaskCount());
        assertEquals(1L, result.getInProgressProcessTaskCount());
        assertEquals(7L, result.getTodoApprovalCount());
        assertEquals(4L, result.getTodayWorkReportCount());
        assertBigDecimal("300.00", result.getTotalContractAmount());
        assertBigDecimal("110.00", result.getTotalReceivedAmount());
        assertBigDecimal("190.00", result.getUnreceivedAmount());
        assertBigDecimal("130.00", result.getTotalCostAmount());
        assertBigDecimal("170.00", result.getTotalProfitAmount());
        assertBigDecimal("0.3833", result.getAverageProfitRate());
        assertBigDecimal("50.0000", result.getAverageProgressPercent());

        ArgumentCaptor<ProjectApprovalTaskPageReqVO> reqCaptor =
                ArgumentCaptor.forClass(ProjectApprovalTaskPageReqVO.class);
        verify(projectApprovalCenterService).getTodoTaskPage(eq(userId), reqCaptor.capture());
        assertEquals(1, reqCaptor.getValue().getPageNo());
        assertEquals(1, reqCaptor.getValue().getPageSize());
    }

    @Test
    void testGetSummary_emptyFactsReturnsZeroCards() {
        Long userId = 10L;
        LocalDate today = LocalDate.now();
        when(projectBaseMapper.selectListForDashboardSummary()).thenReturn(Collections.emptyList());
        when(projectProcessTaskMapper.selectListForDashboardSummary()).thenReturn(Collections.emptyList());
        when(projectWorkReportMapper.selectCountByReportDateAndStatus(eq(today),
                eq(ProjectWorkReportStatusEnum.NORMAL.getStatus()))).thenReturn(null);
        when(projectApprovalCenterService.getTodoTaskPage(eq(userId), org.mockito.ArgumentMatchers.any()))
                .thenReturn(null);

        ProjectDashboardSummaryRespVO result = projectDashboardService.getSummary(userId);

        assertEquals(0L, result.getProjectCount());
        assertEquals(0L, result.getInProgressProjectCount());
        assertEquals(0L, result.getFinishedProjectCount());
        assertEquals(0L, result.getOverdueProjectCount());
        assertEquals(0L, result.getProcessTaskCount());
        assertEquals(0L, result.getInProgressProcessTaskCount());
        assertEquals(0L, result.getTodoApprovalCount());
        assertEquals(0L, result.getTodayWorkReportCount());
        assertBigDecimal("0", result.getTotalContractAmount());
        assertBigDecimal("0", result.getTotalReceivedAmount());
        assertBigDecimal("0", result.getUnreceivedAmount());
        assertBigDecimal("0", result.getTotalCostAmount());
        assertBigDecimal("0", result.getTotalProfitAmount());
        assertBigDecimal("0.0000", result.getAverageProfitRate());
        assertBigDecimal("0.0000", result.getAverageProgressPercent());
    }

    @Test
    void testGetProjectProgress_buildsProgressBucketsStatusDistributionAndProjectList() {
        when(projectBaseMapper.selectListForDashboardProjectProgress()).thenReturn(Arrays.asList(
                project(1L, "PJ-001", "Pump Station Repair", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        "10.0000", LocalDate.of(2026, 7, 20)),
                project(2L, "PJ-002", "Hydraulic Support Repair", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        "35.5000", LocalDate.of(2026, 7, 25)),
                project(3L, "PJ-003", "Coal Cutter Maintenance", ProjectProcessStatusEnum.FINISHED.getStatus(),
                        "100.0000", LocalDate.of(2026, 7, 10)),
                project(4L, "PJ-004", "Conveyor Emergency Repair", "paused",
                        null, LocalDate.of(2026, 7, 15))
        ));

        ProjectDashboardProgressRespVO result = projectDashboardService.getProjectProgress();

        assertEquals(5, result.getProgressBuckets().size());
        assertBucket("0-25", 2L, result.getProgressBuckets().get(0));
        assertBucket("25-50", 1L, result.getProgressBuckets().get(1));
        assertBucket("50-75", 0L, result.getProgressBuckets().get(2));
        assertBucket("75-100", 0L, result.getProgressBuckets().get(3));
        assertBucket("100", 1L, result.getProgressBuckets().get(4));

        assertEquals(3, result.getStatusDistribution().size());
        assertStatus(ProjectProcessStatusEnum.FINISHED.getStatus(), 1L, result.getStatusDistribution().get(0));
        assertStatus(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), 2L, result.getStatusDistribution().get(1));
        assertStatus("paused", 1L, result.getStatusDistribution().get(2));

        List<ProjectDashboardProgressRespVO.ProjectProgressItemRespVO> projects = result.getProjectProgressList();
        assertEquals(4, projects.size());
        assertEquals(3L, projects.get(0).getProjectId());
        assertEquals("PJ-003", projects.get(0).getProjectCode());
        assertBigDecimal("100.0000", projects.get(0).getProgressPercent());
        assertEquals(2L, projects.get(1).getProjectId());
        assertBigDecimal("35.5000", projects.get(1).getProgressPercent());
        assertEquals(1L, projects.get(2).getProjectId());
        assertBigDecimal("10.0000", projects.get(2).getProgressPercent());
        assertEquals(4L, projects.get(3).getProjectId());
        assertBigDecimal("0", projects.get(3).getProgressPercent());
    }

    @Test
    void testGetProjectProgress_emptyProjectsReturnsEmptyChart() {
        when(projectBaseMapper.selectListForDashboardProjectProgress()).thenReturn(Collections.emptyList());

        ProjectDashboardProgressRespVO result = projectDashboardService.getProjectProgress();

        assertEquals(0, result.getProgressBuckets().size());
        assertEquals(0, result.getStatusDistribution().size());
        assertEquals(0, result.getProjectProgressList().size());
    }

    @Test
    void testGetProjectProgress_nullStatusUsesUnknownBucket() {
        when(projectBaseMapper.selectListForDashboardProjectProgress()).thenReturn(Collections.singletonList(
                project(1L, "PJ-001", "Pump Station Repair", null, "10.0000", LocalDate.of(2026, 7, 20))
        ));

        ProjectDashboardProgressRespVO result = projectDashboardService.getProjectProgress();

        assertEquals(1, result.getStatusDistribution().size());
        assertStatus("unknown", 1L, result.getStatusDistribution().get(0));
    }

    @Test
    void testGetProjectStatus_buildsAttachmentStatusDistribution() {
        when(projectBaseMapper.selectListForDashboardSummary()).thenReturn(Arrays.asList(
                project(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), null, null, null, null, null, null, null),
                project(ProjectProcessStatusEnum.FINISHED.getStatus(), null, null, null, null, null, null, null),
                project(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), null, null, null, null, null, null, null)
        ));

        ProjectDashboardProjectStatusRespVO result = projectDashboardService.getProjectStatus();

        assertEquals(3L, result.getTotalProjectCount());
        assertEquals(2, result.getStatusDistributionList().size());
        assertEquals(ProjectProcessStatusEnum.FINISHED.getStatus(), result.getStatusDistributionList().get(0).getStatus());
        assertEquals(1L, result.getStatusDistributionList().get(0).getCount());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), result.getStatusDistributionList().get(1).getStatus());
        assertEquals(2L, result.getStatusDistributionList().get(1).getCount());
        verify(projectBaseMapper).selectListForDashboardSummary();
    }

    @Test
    void testGetProjectRank_buildsProgressRankList() {
        when(projectBaseMapper.selectListForDashboardProjectProgress()).thenReturn(Arrays.asList(
                project(1L, "PJ-001", "Pump Station Repair", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        "10.0000", LocalDate.of(2026, 7, 20)),
                project(2L, "PJ-002", "Hydraulic Support Repair", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        "35.5000", LocalDate.of(2026, 7, 25)),
                project(3L, "PJ-003", "Coal Cutter Maintenance", ProjectProcessStatusEnum.FINISHED.getStatus(),
                        "100.0000", LocalDate.of(2026, 7, 10))
        ));

        ProjectDashboardProjectRankRespVO result = projectDashboardService.getProjectRank();

        assertEquals(3, result.getRankList().size());
        assertEquals(3L, result.getRankList().get(0).getProjectId());
        assertBigDecimal("100.0000", result.getRankList().get(0).getProgressPercent());
        assertEquals(2L, result.getRankList().get(1).getProjectId());
        assertBigDecimal("35.5000", result.getRankList().get(1).getProgressPercent());
        assertEquals(1L, result.getRankList().get(2).getProjectId());
        assertBigDecimal("10.0000", result.getRankList().get(2).getProgressPercent());
        verify(projectBaseMapper).selectListForDashboardProjectProgress();
    }

    @Test
    void testGetProfitRank_buildsProfitRankList() {
        when(projectBaseMapper.selectListForDashboardSummary()).thenReturn(Arrays.asList(
                projectFinance(1L, "PJ-001", "Pump Station Repair", "100.00", "30.00", "40.00", "60.00", "0.6000"),
                projectFinance(2L, "PJ-002", "Hydraulic Support Repair", "200.00", "80.00", "90.00", "110.00", "0.5500"),
                projectFinance(3L, "PJ-003", "Conveyor Emergency Repair", "50.00", "10.00", "60.00", "-10.00", "-0.2000")
        ));

        ProjectDashboardProfitRankRespVO result = projectDashboardService.getProfitRank();

        assertEquals(3, result.getRankList().size());
        ProjectDashboardProfitRankRespVO.ProfitRankItemRespVO first = result.getRankList().get(0);
        assertEquals(2L, first.getProjectId());
        assertEquals("PJ-002", first.getProjectCode());
        assertBigDecimal("200.00", first.getContractAmount());
        assertBigDecimal("80.00", first.getReceivedAmount());
        assertBigDecimal("90.00", first.getTotalCostAmount());
        assertBigDecimal("110.00", first.getProfitAmount());
        assertBigDecimal("0.5500", first.getProfitRate());
        assertEquals(1L, result.getRankList().get(1).getProjectId());
        assertEquals(3L, result.getRankList().get(2).getProjectId());
        verify(projectBaseMapper).selectListForDashboardSummary();
    }

    @Test
    void testGetReceiptTrend_buildsApprovedReceiptTrend() {
        when(projectReceiptRecordMapper.selectListForDashboardReceiptTrend(
                eq(ProjectApprovalStatusEnum.APPROVED.getStatus()))).thenReturn(Arrays.asList(
                        receiptRecord(LocalDate.of(2026, 7, 2), "50.00"),
                        receiptRecord(LocalDate.of(2026, 7, 1), "30.00"),
                        receiptRecord(LocalDate.of(2026, 7, 1), "70.00"),
                        receiptRecord(null, "999.00")
                ));

        ProjectDashboardReceiptTrendRespVO result = projectDashboardService.getReceiptTrend();

        assertBigDecimal("150.00", result.getTotalReceiptAmount());
        assertEquals(3L, result.getTotalReceiptCount());
        assertEquals(2, result.getTrendList().size());
        assertEquals(LocalDate.of(2026, 7, 1), result.getTrendList().get(0).getReceiptDate());
        assertBigDecimal("100.00", result.getTrendList().get(0).getReceiptAmount());
        assertEquals(2L, result.getTrendList().get(0).getReceiptCount());
        assertEquals(LocalDate.of(2026, 7, 2), result.getTrendList().get(1).getReceiptDate());
        assertBigDecimal("50.00", result.getTrendList().get(1).getReceiptAmount());
        assertEquals(1L, result.getTrendList().get(1).getReceiptCount());
        verify(projectReceiptRecordMapper).selectListForDashboardReceiptTrend(
                eq(ProjectApprovalStatusEnum.APPROVED.getStatus()));
    }

    @Test
    void testGetCostStructure_buildsLedgerCostStructure() {
        when(projectCostLedgerMapper.selectListForDashboardCostStructure()).thenReturn(Arrays.asList(
                costLedger(ProjectBizTypeConstants.COST_APPLY, "labor", "100.00"),
                costLedger(ProjectBizTypeConstants.MATERIAL_REQUISITION, "material", "80.00"),
                costLedger(ProjectBizTypeConstants.COST_APPLY, "labor", "50.00"),
                costLedger(null, null, null)
        ));

        ProjectDashboardCostStructureRespVO result = projectDashboardService.getCostStructure();

        assertBigDecimal("230.00", result.getTotalCostAmount());
        assertEquals(4L, result.getLedgerCount());

        assertEquals(3, result.getCostTypeStructureList().size());
        assertEquals("labor", result.getCostTypeStructureList().get(0).getStructureType());
        assertBigDecimal("150.00", result.getCostTypeStructureList().get(0).getAmount());
        assertEquals(2L, result.getCostTypeStructureList().get(0).getLedgerCount());
        assertEquals("material", result.getCostTypeStructureList().get(1).getStructureType());
        assertBigDecimal("80.00", result.getCostTypeStructureList().get(1).getAmount());
        assertEquals(1L, result.getCostTypeStructureList().get(1).getLedgerCount());
        assertEquals("unknown", result.getCostTypeStructureList().get(2).getStructureType());
        assertBigDecimal("0", result.getCostTypeStructureList().get(2).getAmount());
        assertEquals(1L, result.getCostTypeStructureList().get(2).getLedgerCount());

        assertEquals(3, result.getSourceTypeStructureList().size());
        assertEquals(ProjectBizTypeConstants.COST_APPLY,
                result.getSourceTypeStructureList().get(0).getStructureType());
        assertBigDecimal("150.00", result.getSourceTypeStructureList().get(0).getAmount());
        assertEquals(ProjectBizTypeConstants.MATERIAL_REQUISITION,
                result.getSourceTypeStructureList().get(1).getStructureType());
        assertBigDecimal("80.00", result.getSourceTypeStructureList().get(1).getAmount());
        assertEquals("unknown", result.getSourceTypeStructureList().get(2).getStructureType());
        assertBigDecimal("0", result.getSourceTypeStructureList().get(2).getAmount());

        verify(projectCostLedgerMapper).selectListForDashboardCostStructure();
    }

    @Test
    void testGetCostStructure_emptyLedgerReturnsZeroAndEmptyLists() {
        when(projectCostLedgerMapper.selectListForDashboardCostStructure()).thenReturn(Collections.emptyList());

        ProjectDashboardCostStructureRespVO result = projectDashboardService.getCostStructure();

        assertBigDecimal("0", result.getTotalCostAmount());
        assertEquals(0L, result.getLedgerCount());
        assertEquals(0, result.getCostTypeStructureList().size());
        assertEquals(0, result.getSourceTypeStructureList().size());
    }

    @Test
    void testGetWarningList_buildsInventoryWarningList() {
        when(projectMaterialMapper.selectListForDashboardWarningList()).thenReturn(Arrays.asList(
                materialWarning(1001L, "MAT-LOW", "Bearing", "6205", "pcs",
                        "10.0000", "5.0000", "3.0000", null),
                materialWarning(1002L, "MAT-AI", "Seal", "A-10", "pcs",
                        "10.0000", "20.0000", "13.0000", "normal"),
                materialWarning(1003L, "MAT-NORMAL", "Cable", "4mm", "m",
                        "5.0000", "2.0000", "1.0000", "normal"),
                materialWarning(1004L, "MAT-OK", "Bolt", "M8", "pcs",
                        "10.0000", "30.0000", "25.0000", "normal"),
                materialWarning(1005L, "MAT-NO-SAFE", "Washer", "M8", "pcs",
                        null, "0.0000", "0.0000", null),
                materialWarning(1006L, "MAT-WARNING-DISABLED", "Gasket", "M8", "pcs",
                        "0.0000", "0.0000", "0.0000", null)
        ));

        ProjectDashboardWarningListRespVO result = projectDashboardService.getWarningList();

        assertEquals(3L, result.getTotalWarningCount());
        assertEquals(2L, result.getHighWarningCount());
        assertEquals(1L, result.getMediumWarningCount());
        assertEquals(0L, result.getLowWarningCount());
        assertEquals(2, result.getWarningDistributionList().size());
        assertWarningDistribution("high", 2L, result.getWarningDistributionList().get(0));
        assertWarningDistribution("medium", 1L, result.getWarningDistributionList().get(1));

        assertEquals(3, result.getWarningList().size());
        ProjectDashboardWarningListRespVO.WarningMaterialRespVO first = result.getWarningList().get(0);
        assertEquals(1001L, first.getMaterialId());
        assertEquals("MAT-LOW", first.getMaterialCode());
        assertEquals("Bearing", first.getMaterialName());
        assertEquals("6205", first.getSpecModel());
        assertEquals("pcs", first.getUnit());
        assertEquals("high", first.getWarningLevel());
        assertBigDecimal("10.0000", first.getSafeStock());
        assertBigDecimal("5.0000", first.getCurrentStock());
        assertBigDecimal("3.0000", first.getAvailableStock());
        assertBigDecimal("7.0000", first.getStockGap());
        assertEquals("available_stock_below_safe_stock", first.getWarningReason());

        ProjectDashboardWarningListRespVO.WarningMaterialRespVO second = result.getWarningList().get(1);
        assertEquals(1003L, second.getMaterialId());
        assertEquals("high", second.getWarningLevel());
        assertBigDecimal("4.0000", second.getStockGap());

        ProjectDashboardWarningListRespVO.WarningMaterialRespVO third = result.getWarningList().get(2);
        assertEquals(1002L, third.getMaterialId());
        assertEquals("medium", third.getWarningLevel());
        assertBigDecimal("0", third.getStockGap());
        assertEquals("available_stock_near_safe_stock", third.getWarningReason());
        verify(projectMaterialMapper).selectListForDashboardWarningList();
    }

    @Test
    void testGetWarningList_emptyMaterialsReturnsZeroAndEmptyLists() {
        when(projectMaterialMapper.selectListForDashboardWarningList()).thenReturn(Collections.emptyList());

        ProjectDashboardWarningListRespVO result = projectDashboardService.getWarningList();

        assertEquals(0L, result.getTotalWarningCount());
        assertEquals(0L, result.getHighWarningCount());
        assertEquals(0L, result.getMediumWarningCount());
        assertEquals(0L, result.getLowWarningCount());
        assertEquals(0, result.getWarningDistributionList().size());
        assertEquals(0, result.getWarningList().size());
    }

    @Test
    void testGetWorkHours_buildsProjectDeptAndUserStatistics() {
        List<ProjectProcessTaskDO> tasks = Arrays.asList(
                ProjectProcessTaskDO.builder().id(101L).projectId(1L).targetQty(decimal("10")).build(),
                ProjectProcessTaskDO.builder().id(102L).projectId(2L).targetQty(decimal("20")).build());
        when(projectProcessTaskMapper.selectQuantityFactsByAuthorizedReportTaskIds(Arrays.asList(101L, 102L)))
                .thenReturn(tasks);
        Map<Long, ProjectWorkReportQuantityService.Summary> summaries = new HashMap<>();
        summaries.put(101L, new ProjectWorkReportQuantityService.Summary(decimal("5.5"), decimal("4.5"), null));
        summaries.put(102L, new ProjectWorkReportQuantityService.Summary(decimal("4"), decimal("16"), null));
        when(quantityService.summarizeAuthorizedTasks(tasks)).thenReturn(summaries);
        when(projectWorkReportMapper.selectListForDashboardWorkHours(eq(ProjectWorkReportStatusEnum.NORMAL.getStatus())))
                .thenReturn(Arrays.asList(
                        workReport(1L, 10L, 100L, "2.5000"),
                        workReport(1L, 10L, 101L, "3.0000"),
                        workReport(2L, 20L, 100L, "4.0000")
                ));
        when(projectBaseMapper.selectListForDashboardWorkHourProjects(Arrays.asList(1L, 2L)))
                .thenReturn(Arrays.asList(
                        project(1L, "PJ-001", "Pump Station Repair", null, null, null),
                        project(2L, "PJ-002", "Hydraulic Support Repair", null, null, null)
                ));

        ProjectDashboardWorkHoursRespVO result = projectDashboardService.getWorkHours();

        org.junit.jupiter.api.Assertions.assertNull(result.getTotalWorkHours());
        assertEquals(3L, result.getReportCount());

        assertEquals(2, result.getProjectWorkHoursList().size());
        ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO firstProject =
                result.getProjectWorkHoursList().get(0);
        assertEquals(1L, firstProject.getProjectId());
        assertEquals("PJ-001", firstProject.getProjectCode());
        assertEquals("Pump Station Repair", firstProject.getProjectName());
        assertBigDecimal("5.5000", firstProject.getGroupReportedQty());
        assertBigDecimal("5.5000", firstProject.getTaskReportedQty());
        assertBigDecimal("55", firstProject.getTaskProgressPercent());
        assertEquals(2L, firstProject.getReportCount());
        ProjectDashboardWorkHoursRespVO.ProjectWorkHoursRespVO secondProject =
                result.getProjectWorkHoursList().get(1);
        assertEquals(2L, secondProject.getProjectId());
        assertBigDecimal("4.0000", secondProject.getGroupReportedQty());
        assertEquals(1L, secondProject.getReportCount());

        assertEquals(2, result.getDeptWorkHoursList().size());
        assertEquals(10L, result.getDeptWorkHoursList().get(0).getDeptId());
        assertBigDecimal("5.5000", result.getDeptWorkHoursList().get(0).getGroupReportedQty());
        assertEquals(2L, result.getDeptWorkHoursList().get(0).getReportCount());
        assertEquals(20L, result.getDeptWorkHoursList().get(1).getDeptId());
        assertBigDecimal("4.0000", result.getDeptWorkHoursList().get(1).getGroupReportedQty());

        assertEquals(3, result.getUserWorkHoursList().size());
        assertEquals(100L, result.getUserWorkHoursList().get(0).getUserId());
        assertBigDecimal("2.5000", result.getUserWorkHoursList().get(0).getGroupReportedQty());
        assertEquals(1L, result.getUserWorkHoursList().get(0).getReportCount());
        assertEquals(100L, result.getUserWorkHoursList().get(1).getUserId());
        assertBigDecimal("4.0000", result.getUserWorkHoursList().get(1).getGroupReportedQty());
        assertEquals(101L, result.getUserWorkHoursList().get(2).getUserId());
        assertBigDecimal("3.0000", result.getUserWorkHoursList().get(2).getGroupReportedQty());
        assertBigDecimal("5.5000", result.getUserWorkHoursList().get(2).getTaskReportedQty());
    }

    @Test
    void testGetWorkHours_emptyReportsReturnsZeroAndEmptyLists() {
        when(projectWorkReportMapper.selectListForDashboardWorkHours(eq(ProjectWorkReportStatusEnum.NORMAL.getStatus())))
                .thenReturn(Collections.emptyList());

        ProjectDashboardWorkHoursRespVO result = projectDashboardService.getWorkHours();

        org.junit.jupiter.api.Assertions.assertNull(result.getTotalWorkHours());
        assertEquals(0L, result.getReportCount());
        assertEquals(0, result.getProjectWorkHoursList().size());
        assertEquals(0, result.getDeptWorkHoursList().size());
        assertEquals(0, result.getUserWorkHoursList().size());
    }

    @Test
    void testGetMaterial_buildsConfirmedRequisitionStatistics() {
        when(projectMaterialRequisitionMapper.selectListForDashboardMaterial(
                eq(ProjectApprovalStatusEnum.CONFIRMED.getStatus()))).thenReturn(Arrays.asList(
                        materialRequisition(10L, 1L),
                        materialRequisition(11L, 1L),
                        materialRequisition(12L, 2L)
                ));
        when(projectMaterialRequisitionItemMapper.selectListByRequisitionIds(Arrays.asList(10L, 11L, 12L)))
                .thenReturn(Arrays.asList(
                        materialItem(10L, 1000L, "2.0000", "20.00"),
                        materialItem(10L, 1001L, "1.5000", "15.00"),
                        materialItem(11L, 1000L, "3.0000", "30.00"),
                        materialItem(12L, 1002L, "4.0000", "40.00")
                ));
        when(projectBaseMapper.selectListForDashboardMaterialProjects(Arrays.asList(1L, 2L)))
                .thenReturn(Arrays.asList(
                        project(1L, "PJ-001", "Pump Station Repair", null, null, null),
                        project(2L, "PJ-002", "Hydraulic Support Repair", null, null, null)
                ));
        when(projectMaterialMapper.selectListForDashboardMaterials(Arrays.asList(1000L, 1001L, 1002L)))
                .thenReturn(Arrays.asList(
                        material(1000L, "MAT-001", "Bearing", "6205", "pcs"),
                        material(1001L, "MAT-002", "Seal", "A-10", "pcs"),
                        material(1002L, "MAT-003", "Cable", "4mm", "m")
                ));

        ProjectDashboardMaterialRespVO result = projectDashboardService.getMaterial();

        assertBigDecimal("105.00", result.getTotalAmount());
        assertBigDecimal("10.5000", result.getTotalQuantity());
        assertEquals(3L, result.getRequisitionCount());
        assertEquals(4L, result.getItemCount());

        assertEquals(2, result.getProjectMaterialList().size());
        ProjectDashboardMaterialRespVO.ProjectMaterialRespVO firstProject =
                result.getProjectMaterialList().get(0);
        assertEquals(1L, firstProject.getProjectId());
        assertEquals("PJ-001", firstProject.getProjectCode());
        assertEquals("Pump Station Repair", firstProject.getProjectName());
        assertBigDecimal("65.00", firstProject.getAmount());
        assertBigDecimal("6.5000", firstProject.getQuantity());
        assertEquals(2L, firstProject.getRequisitionCount());
        assertEquals(3L, firstProject.getItemCount());
        ProjectDashboardMaterialRespVO.ProjectMaterialRespVO secondProject =
                result.getProjectMaterialList().get(1);
        assertEquals(2L, secondProject.getProjectId());
        assertBigDecimal("40.00", secondProject.getAmount());
        assertBigDecimal("4.0000", secondProject.getQuantity());
        assertEquals(1L, secondProject.getRequisitionCount());

        assertEquals(3, result.getMaterialList().size());
        ProjectDashboardMaterialRespVO.MaterialRespVO firstMaterial = result.getMaterialList().get(0);
        assertEquals(1000L, firstMaterial.getMaterialId());
        assertEquals("MAT-001", firstMaterial.getMaterialCode());
        assertEquals("Bearing", firstMaterial.getMaterialName());
        assertEquals("6205", firstMaterial.getSpecModel());
        assertEquals("pcs", firstMaterial.getUnit());
        assertBigDecimal("50.00", firstMaterial.getAmount());
        assertBigDecimal("5.0000", firstMaterial.getQuantity());
        assertEquals(2L, firstMaterial.getItemCount());
        assertEquals(1002L, result.getMaterialList().get(1).getMaterialId());
        assertBigDecimal("40.00", result.getMaterialList().get(1).getAmount());
        assertEquals(1001L, result.getMaterialList().get(2).getMaterialId());
        assertBigDecimal("15.00", result.getMaterialList().get(2).getAmount());

        verify(projectMaterialRequisitionMapper).selectListForDashboardMaterial(
                eq(ProjectApprovalStatusEnum.CONFIRMED.getStatus()));
    }

    @Test
    void testGetMaterial_emptyRequisitionsReturnsZeroAndEmptyLists() {
        when(projectMaterialRequisitionMapper.selectListForDashboardMaterial(
                eq(ProjectApprovalStatusEnum.CONFIRMED.getStatus()))).thenReturn(Collections.emptyList());

        ProjectDashboardMaterialRespVO result = projectDashboardService.getMaterial();

        assertBigDecimal("0", result.getTotalAmount());
        assertBigDecimal("0", result.getTotalQuantity());
        assertEquals(0L, result.getRequisitionCount());
        assertEquals(0L, result.getItemCount());
        assertEquals(0, result.getProjectMaterialList().size());
        assertEquals(0, result.getMaterialList().size());
    }

    @Test
    void testGetExpense_buildsConfirmedCostApplyStatistics() {
        when(projectCostLedgerMapper.selectListForDashboardCostStructure())
                .thenReturn(Arrays.asList(
                        costLedger(ProjectBizTypeConstants.COST_APPLY, "labor", "100.00").setProjectId(1L),
                        costLedger(ProjectBizTypeConstants.COST_APPLY, "transport", "50.00").setProjectId(1L),
                        costLedger(ProjectBizTypeConstants.COST_APPLY, "labor", "200.00").setProjectId(2L)
                ));
        when(projectBaseMapper.selectListForDashboardExpenseProjects(Arrays.asList(1L, 2L)))
                .thenReturn(Arrays.asList(
                        project(1L, "PJ-001", "Pump Station Repair", null, null, null),
                        project(2L, "PJ-002", "Hydraulic Support Repair", null, null, null)
                ));

        ProjectDashboardExpenseRespVO result = projectDashboardService.getExpense();

        assertBigDecimal("350.00", result.getTotalAmount());
        assertEquals(3L, result.getApplyCount());

        assertEquals(2, result.getProjectExpenseList().size());
        ProjectDashboardExpenseRespVO.ProjectExpenseRespVO firstProject =
                result.getProjectExpenseList().get(0);
        assertEquals(2L, firstProject.getProjectId());
        assertEquals("PJ-002", firstProject.getProjectCode());
        assertEquals("Hydraulic Support Repair", firstProject.getProjectName());
        assertBigDecimal("200.00", firstProject.getAmount());
        assertEquals(1L, firstProject.getApplyCount());
        ProjectDashboardExpenseRespVO.ProjectExpenseRespVO secondProject =
                result.getProjectExpenseList().get(1);
        assertEquals(1L, secondProject.getProjectId());
        assertEquals("PJ-001", secondProject.getProjectCode());
        assertBigDecimal("150.00", secondProject.getAmount());
        assertEquals(2L, secondProject.getApplyCount());

        assertEquals(2, result.getCostTypeExpenseList().size());
        ProjectDashboardExpenseRespVO.CostTypeExpenseRespVO firstType =
                result.getCostTypeExpenseList().get(0);
        assertEquals("labor", firstType.getCostType());
        assertBigDecimal("300.00", firstType.getAmount());
        assertEquals(2L, firstType.getApplyCount());
        assertEquals("transport", result.getCostTypeExpenseList().get(1).getCostType());
        assertBigDecimal("50.00", result.getCostTypeExpenseList().get(1).getAmount());
        assertEquals(1L, result.getCostTypeExpenseList().get(1).getApplyCount());

        verify(projectCostLedgerMapper).selectListForDashboardCostStructure();
    }

    @Test
    void testGetExpense_emptyAppliesReturnsZeroAndEmptyLists() {
        when(projectCostLedgerMapper.selectListForDashboardCostStructure()).thenReturn(Collections.emptyList());

        ProjectDashboardExpenseRespVO result = projectDashboardService.getExpense();

        assertBigDecimal("0", result.getTotalAmount());
        assertEquals(0L, result.getApplyCount());
        assertEquals(0, result.getProjectExpenseList().size());
        assertEquals(0, result.getCostTypeExpenseList().size());
    }

    @Test
    void testGetOverdueProjects_filtersAndRanksOverdueProjects() {
        LocalDate today = LocalDate.now();
        when(projectBaseMapper.selectListForDashboardOverdueProjects(eq(today))).thenReturn(Arrays.asList(
                project(1L, "PJ-001", "Pump Station Repair", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        "60.0000", today.minusDays(2)),
                project(2L, "PJ-002", "Finished Project", ProjectProcessStatusEnum.FINISHED.getStatus(),
                        "100.0000", today.minusDays(5)),
                project(3L, "PJ-003", "Conveyor Emergency Repair", "paused",
                        null, today.minusDays(4)),
                project(4L, "PJ-004", "Canceled Project", ProjectProcessStatusEnum.CANCELED.getStatus(),
                        "10.0000", today.minusDays(3)),
                project(5L, "PJ-005", "Future Project", ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                        "20.0000", today.plusDays(1))
        ));

        ProjectDashboardOverdueRespVO result = projectDashboardService.getOverdueProjects();

        assertEquals(2L, result.getOverdueCount());
        assertEquals(2, result.getOverdueProjectList().size());

        ProjectDashboardOverdueRespVO.OverdueProjectRespVO firstProject =
                result.getOverdueProjectList().get(0);
        assertEquals(3L, firstProject.getProjectId());
        assertEquals("PJ-003", firstProject.getProjectCode());
        assertEquals("Conveyor Emergency Repair", firstProject.getProjectName());
        assertEquals("paused", firstProject.getStatus());
        assertBigDecimal("0", firstProject.getProgressPercent());
        assertEquals(today.minusDays(4), firstProject.getPlanFinishDate());
        assertEquals(4L, firstProject.getOverdueDays());

        ProjectDashboardOverdueRespVO.OverdueProjectRespVO secondProject =
                result.getOverdueProjectList().get(1);
        assertEquals(1L, secondProject.getProjectId());
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(), secondProject.getStatus());
        assertBigDecimal("60.0000", secondProject.getProgressPercent());
        assertEquals(today.minusDays(2), secondProject.getPlanFinishDate());
        assertEquals(2L, secondProject.getOverdueDays());

        verify(projectBaseMapper).selectListForDashboardOverdueProjects(eq(today));
    }

    @Test
    void testGetOverdueProjects_emptyCandidatesReturnsZeroAndEmptyList() {
        LocalDate today = LocalDate.now();
        when(projectBaseMapper.selectListForDashboardOverdueProjects(eq(today))).thenReturn(Collections.emptyList());

        ProjectDashboardOverdueRespVO result = projectDashboardService.getOverdueProjects();

        assertEquals(0L, result.getOverdueCount());
        assertEquals(0, result.getOverdueProjectList().size());
    }

    @Test
    void testGetAiInsights_buildsRiskDistributionAndRecentInsights() {
        LocalDateTime latestTime = LocalDateTime.of(2026, 7, 2, 16, 30);
        when(projectAiAnalysisResultMapper.selectListForDashboardAiInsights(eq(20))).thenReturn(Arrays.asList(
                aiResult(10L, 100L, "cost_apply", 2001L, "high", "系统识别到费用金额偏高。",
                        "rule-engine-v1", latestTime),
                aiResult(11L, 101L, "material_requisition", 3001L, "medium", "建议关注库存不足风险。",
                        "rule-engine-v1", latestTime.minusMinutes(5)),
                aiResult(12L, 102L, "project", 1001L, "normal", "项目经营暂无明显异常。",
                        "rule-engine-v1", latestTime.minusMinutes(10)),
                aiResult(13L, 103L, "inventory", 5001L, "high", "可能存在低库存风险。",
                        "rule-engine-v1", latestTime.minusMinutes(15))
        ));

        ProjectDashboardAiInsightsRespVO result = projectDashboardService.getAiInsights();

        assertEquals(4L, result.getTotalResultCount());
        assertEquals(2L, result.getHighRiskCount());
        assertEquals(1L, result.getMediumRiskCount());
        assertEquals(1L, result.getNormalRiskCount());
        assertEquals(latestTime, result.getLatestAnalysisTime());

        assertEquals(3, result.getRiskDistributionList().size());
        assertRiskDistribution("high", 2L, result.getRiskDistributionList().get(0));
        assertRiskDistribution("medium", 1L, result.getRiskDistributionList().get(1));
        assertRiskDistribution("normal", 1L, result.getRiskDistributionList().get(2));

        assertEquals(4, result.getInsightList().size());
        ProjectDashboardAiInsightsRespVO.AiInsightRespVO firstInsight = result.getInsightList().get(0);
        assertEquals(10L, firstInsight.getResultId());
        assertEquals(100L, firstInsight.getTaskId());
        assertEquals("cost_apply", firstInsight.getBizType());
        assertEquals(2001L, firstInsight.getBizId());
        assertEquals("high", firstInsight.getRiskLevel());
        assertEquals("系统识别到费用金额偏高。", firstInsight.getSummary());
        assertEquals("rule-engine-v1", firstInsight.getModelName());
        assertEquals(latestTime, firstInsight.getAnalysisTime());
        assertEquals("cost_apply", firstInsight.getResultJson().get("bizType"));
        assertEquals(2001L, firstInsight.getEvidenceJson().get("bizId"));

        verify(projectAiAnalysisResultMapper).selectListForDashboardAiInsights(eq(20));
    }

    @Test
    void testGetAiInsights_emptyResultsReturnsZeroAndEmptyLists() {
        when(projectAiAnalysisResultMapper.selectListForDashboardAiInsights(eq(20)))
                .thenReturn(Collections.emptyList());

        ProjectDashboardAiInsightsRespVO result = projectDashboardService.getAiInsights();

        assertEquals(0L, result.getTotalResultCount());
        assertEquals(0L, result.getHighRiskCount());
        assertEquals(0L, result.getMediumRiskCount());
        assertEquals(0L, result.getNormalRiskCount());
        assertEquals(null, result.getLatestAnalysisTime());
        assertEquals(0, result.getRiskDistributionList().size());
        assertEquals(0, result.getInsightList().size());
    }

    private ProjectBaseDO project(String status, String contractAmount, String receivedAmount, String totalCostAmount,
                                  String profitAmount, String profitRate, String progressPercent,
                                  LocalDate planFinishDate) {
        return ProjectBaseDO.builder()
                .status(status)
                .contractAmount(decimal(contractAmount))
                .receivedAmount(decimal(receivedAmount))
                .totalCostAmount(decimal(totalCostAmount))
                .profitAmount(decimal(profitAmount))
                .profitRate(decimal(profitRate))
                .progressPercent(decimal(progressPercent))
                .planFinishDate(planFinishDate)
                .build();
    }

    private ProjectBaseDO project(Long id, String projectCode, String projectName, String status,
                                  String progressPercent, LocalDate planFinishDate) {
        return ProjectBaseDO.builder()
                .id(id)
                .projectCode(projectCode)
                .projectName(projectName)
                .status(status)
                .progressPercent(decimal(progressPercent))
                .planFinishDate(planFinishDate)
                .build();
    }

    private ProjectBaseDO projectFinance(Long id, String projectCode, String projectName, String contractAmount,
                                         String receivedAmount, String totalCostAmount, String profitAmount,
                                         String profitRate) {
        return ProjectBaseDO.builder()
                .id(id)
                .projectCode(projectCode)
                .projectName(projectName)
                .contractAmount(decimal(contractAmount))
                .receivedAmount(decimal(receivedAmount))
                .totalCostAmount(decimal(totalCostAmount))
                .profitAmount(decimal(profitAmount))
                .profitRate(decimal(profitRate))
                .build();
    }

    private ProjectReceiptRecordDO receiptRecord(LocalDate receiptDate, String receiptAmount) {
        return ProjectReceiptRecordDO.builder()
                .receiptDate(receiptDate)
                .receiptAmount(decimal(receiptAmount))
                .approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus())
                .build();
    }

    private ProjectProcessTaskDO processTask(String status) {
        return ProjectProcessTaskDO.builder().status(status).build();
    }

    private ProjectWorkReportDO workReport(Long projectId, Long reportDeptId, Long reportUserId, String quantity) {
        return ProjectWorkReportDO.builder()
                .projectId(projectId)
                .processTaskId(projectId + 100L)
                .reportDeptId(reportDeptId)
                .reportUserId(reportUserId)
                .completedQty(decimal(quantity))
                .status(ProjectWorkReportStatusEnum.NORMAL.getStatus())
                .build();
    }

    private ProjectMaterialRequisitionDO materialRequisition(Long id, Long projectId) {
        return ProjectMaterialRequisitionDO.builder()
                .id(id)
                .projectId(projectId)
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .build();
    }

    private ProjectMaterialRequisitionItemDO materialItem(Long requisitionId, Long materialId, String qty,
                                                          String amount) {
        return ProjectMaterialRequisitionItemDO.builder()
                .requisitionId(requisitionId)
                .materialId(materialId)
                .qty(decimal(qty))
                .amount(decimal(amount))
                .build();
    }

    private ProjectMaterialDO material(Long id, String materialCode, String materialName, String specModel,
                                       String unit) {
        return ProjectMaterialDO.builder()
                .id(id)
                .materialCode(materialCode)
                .materialName(materialName)
                .specModel(specModel)
                .unit(unit)
                .build();
    }

    private ProjectMaterialDO materialWarning(Long id, String materialCode, String materialName, String specModel,
                                              String unit, String safeStock, String currentStock,
                                              String availableStock, String warningLevel) {
        return ProjectMaterialDO.builder()
                .id(id)
                .materialCode(materialCode)
                .materialName(materialName)
                .specModel(specModel)
                .unit(unit)
                .safeStock(decimal(safeStock))
                .currentStock(decimal(currentStock))
                .availableStock(decimal(availableStock))
                .warningLevel(warningLevel)
                .build();
    }

    private ProjectCostApplyDO costApply(Long id, Long projectId, String costType, String amount) {
        return ProjectCostApplyDO.builder()
                .id(id)
                .projectId(projectId)
                .costType(costType)
                .amount(decimal(amount))
                .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus())
                .build();
    }

    private ProjectCostLedgerDO costLedger(String sourceType, String costType, String amount) {
        return ProjectCostLedgerDO.builder()
                .sourceType(sourceType)
                .costType(costType)
                .amount(decimal(amount))
                .build();
    }

    private ProjectAiAnalysisResultDO aiResult(Long id, Long taskId, String bizType, Long bizId, String riskLevel,
                                               String summary, String modelName, LocalDateTime createTime) {
        ProjectAiAnalysisResultDO result = new ProjectAiAnalysisResultDO();
        result.setId(id);
        result.setTaskId(taskId);
        result.setBizType(bizType);
        result.setBizId(bizId);
        result.setRiskLevel(riskLevel);
        result.setSummary(summary);
        result.setModelName(modelName);
        result.setResultJson(mapOf("bizType", bizType));
        result.setEvidenceJson(mapOf("bizId", bizId));
        result.setCreateTime(createTime);
        return result;
    }

    private Map<String, Object> mapOf(String key, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put(key, value);
        return map;
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void assertBucket(String expectedLabel, Long expectedCount,
                              ProjectDashboardProgressRespVO.ProgressBucketRespVO bucket) {
        assertEquals(expectedLabel, bucket.getLabel());
        assertEquals(expectedCount, bucket.getCount());
    }

    private void assertStatus(String expectedStatus, Long expectedCount,
                              ProjectDashboardProgressRespVO.StatusDistributionRespVO status) {
        assertEquals(expectedStatus, status.getStatus());
        assertEquals(expectedCount, status.getCount());
    }

    private void assertRiskDistribution(String expectedRiskLevel, Long expectedCount,
                                        ProjectDashboardAiInsightsRespVO.RiskDistributionRespVO distribution) {
        assertEquals(expectedRiskLevel, distribution.getRiskLevel());
        assertEquals(expectedCount, distribution.getCount());
    }

    private void assertWarningDistribution(String expectedWarningLevel, Long expectedCount,
            ProjectDashboardWarningListRespVO.WarningDistributionRespVO distribution) {
        assertEquals(expectedWarningLevel, distribution.getWarningLevel());
        assertEquals(expectedCount, distribution.getCount());
    }

}
