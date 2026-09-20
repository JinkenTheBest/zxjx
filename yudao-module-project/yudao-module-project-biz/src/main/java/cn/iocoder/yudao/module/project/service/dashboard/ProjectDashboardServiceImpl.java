package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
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
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterService;
import cn.iocoder.yudao.module.project.service.project.ProjectAcceptanceProgressQuery;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
public class ProjectDashboardServiceImpl implements ProjectDashboardService {

    private static final int AI_INSIGHT_LIMIT = 20;

    private final ProjectDashboardProjectAssembler projectAssembler = new ProjectDashboardProjectAssembler();
    private final ProjectDashboardFinanceAssembler financeAssembler = new ProjectDashboardFinanceAssembler();
    private final ProjectDashboardOutsourcingExpenseAssembler outsourcingExpenseAssembler =
            new ProjectDashboardOutsourcingExpenseAssembler();
    private final ProjectDashboardMaterialAssembler materialAssembler = new ProjectDashboardMaterialAssembler();
    private final ProjectDashboardWorkHoursAssembler workHoursAssembler = new ProjectDashboardWorkHoursAssembler();
    private final ProjectDashboardWarningAssembler warningAssembler = new ProjectDashboardWarningAssembler();
    private final ProjectDashboardAiInsightsAssembler aiInsightsAssembler = new ProjectDashboardAiInsightsAssembler();
    private final ProjectDashboardReworkAssembler reworkAssembler = new ProjectDashboardReworkAssembler();
    private final ProjectDashboardCapacityAssembler capacityAssembler = new ProjectDashboardCapacityAssembler();
    private final ProjectDashboardCustomerTrendAssembler customerTrendAssembler =
            new ProjectDashboardCustomerTrendAssembler();
    private final ProjectDashboardMonthlyCutoffAssembler monthlyCutoffAssembler =
            new ProjectDashboardMonthlyCutoffAssembler();

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Resource
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectApprovalCenterService projectApprovalCenterService;
    @Resource
    private ProjectAcceptanceProgressQuery projectAcceptanceProgressQuery;

    @Override
    public ProjectDashboardSummaryRespVO getSummary(Long userId) {
        LocalDate today = LocalDate.now();
        List<ProjectBaseDO> projects = withAcceptanceProgress(
                projectBaseMapper.selectListForDashboardSummary());
        projects.forEach(ProjectProfitCalculator::refresh);
        List<ProjectProcessTaskDO> processTasks = ProjectDashboardCommon.emptyIfNull(
                projectProcessTaskMapper.selectListForDashboardSummary());

        BigDecimal totalContractAmount = projectAssembler.sumProjectAmount(projects, ProjectBaseDO::getContractAmount);
        BigDecimal totalReceivedAmount = projectAssembler.sumProjectAmount(projects, ProjectBaseDO::getReceivedAmount);
        BigDecimal totalCostAmount = projectAssembler.sumProjectAmount(projects, ProjectBaseDO::getTotalCostAmount);
        BigDecimal totalProfitAmount = projectAssembler.sumProjectAmount(projects, ProjectBaseDO::getProfitAmount);

        return new ProjectDashboardSummaryRespVO()
                .setProjectCount((long) projects.size())
                .setInProgressProjectCount(projectAssembler.countProjectsByStatus(projects,
                        ProjectProcessStatusEnum.IN_PROGRESS.getStatus()))
                .setFinishedProjectCount(projectAssembler.countProjectsByStatus(projects,
                        ProjectProcessStatusEnum.FINISHED.getStatus()))
                .setOverdueProjectCount(projectAssembler.countOverdueProjects(projects, today))
                .setProcessTaskCount((long) processTasks.size())
                .setInProgressProcessTaskCount(projectAssembler.countProcessTasksByStatus(processTasks,
                        ProjectProcessStatusEnum.IN_PROGRESS.getStatus()))
                .setTodoApprovalCount(getTodoApprovalCount(userId))
                .setTodayWorkReportCount(ProjectDashboardCommon.defaultLong(
                        projectWorkReportMapper.selectCountByReportDateAndStatus(
                                today, ProjectWorkReportStatusEnum.NORMAL.getStatus())))
                .setTotalContractAmount(totalContractAmount)
                .setTotalReceivedAmount(totalReceivedAmount)
                .setUnreceivedAmount(totalContractAmount.subtract(totalReceivedAmount))
                .setTotalCostAmount(totalCostAmount)
                .setTotalProfitAmount(totalProfitAmount)
                .setAverageProfitRate(projectAssembler.averageProjectAmount(projects, ProjectBaseDO::getProfitRate,
                        ProjectDashboardProjectAssembler.RATE_SCALE))
                .setAverageProgressPercent(projectAssembler.averageProjectAmount(projects,
                        ProjectBaseDO::getProgressPercent, ProjectDashboardProjectAssembler.PROGRESS_SCALE));
    }

    @Override
    public ProjectDashboardProgressRespVO getProjectProgress() {
        return projectAssembler.buildProjectProgress(withAcceptanceProgress(
                projectBaseMapper.selectListForDashboardProjectProgress()));
    }

    @Override
    public ProjectDashboardProjectStatusRespVO getProjectStatus() {
        return projectAssembler.buildProjectStatus(ProjectDashboardCommon.emptyIfNull(
                projectBaseMapper.selectListForDashboardSummary()));
    }

    @Override
    public ProjectDashboardProjectRankRespVO getProjectRank() {
        return projectAssembler.buildProjectRank(withAcceptanceProgress(
                projectBaseMapper.selectListForDashboardProjectProgress()));
    }

    @Override
    public ProjectDashboardProfitRankRespVO getProfitRank() {
        return projectAssembler.buildProfitRank(ProjectDashboardCommon.emptyIfNull(
                projectBaseMapper.selectListForDashboardSummary()));
    }

    @Override
    public ProjectDashboardCostStructureRespVO getCostStructure() {
        return financeAssembler.buildCostStructure(ProjectDashboardCommon.emptyIfNull(
                projectCostLedgerMapper.selectListForDashboardCostStructure()));
    }

    @Override
    public ProjectDashboardReceiptTrendRespVO getReceiptTrend() {
        return financeAssembler.buildReceiptTrend(ProjectDashboardCommon.emptyIfNull(
                projectReceiptRecordMapper.selectListForDashboardReceiptTrend(
                        ProjectApprovalStatusEnum.APPROVED.getStatus())));
    }

    @Override
    public ProjectDashboardWarningListRespVO getWarningList() {
        return warningAssembler.buildWarningList(ProjectDashboardCommon.emptyIfNull(
                projectMaterialMapper.selectListForDashboardWarningList()));
    }

    @Override
    public ProjectDashboardWorkHoursRespVO getWorkHours() {
        List<ProjectWorkReportDO> workReports = ProjectDashboardCommon.emptyIfNull(
                projectWorkReportMapper.selectListForDashboardWorkHours(
                        ProjectWorkReportStatusEnum.NORMAL.getStatus()));
        Map<Long, ProjectBaseDO> projectMap = selectProjectMap(workHoursAssembler.collectProjectIds(workReports),
                projectBaseMapper::selectListForDashboardWorkHourProjects);
        return workHoursAssembler.buildWorkHours(workReports, projectMap);
    }

    @Override
    public ProjectDashboardMaterialRespVO getMaterial() {
        List<ProjectMaterialRequisitionDO> requisitions = ProjectDashboardCommon.emptyIfNull(
                projectMaterialRequisitionMapper.selectListForDashboardMaterial(
                        ProjectApprovalStatusEnum.CONFIRMED.getStatus()));
        List<Long> requisitionIds = materialAssembler.collectRequisitionIds(requisitions);
        List<ProjectMaterialRequisitionItemDO> items = ProjectDashboardCommon.emptyIfNull(
                projectMaterialRequisitionItemMapper.selectListByRequisitionIds(requisitionIds));
        Map<Long, ProjectMaterialRequisitionDO> requisitionMap = requisitions.stream()
                .filter(requisition -> requisition.getId() != null)
                .collect(Collectors.toMap(ProjectMaterialRequisitionDO::getId, Function.identity(),
                        (first, second) -> first));
        Map<Long, ProjectBaseDO> projectMap = selectProjectMap(
                materialAssembler.collectProjectIds(items, requisitionMap),
                projectBaseMapper::selectListForDashboardMaterialProjects);
        Map<Long, ProjectMaterialDO> materialMap = selectMaterialMap(materialAssembler.collectMaterialIds(items));
        return materialAssembler.buildMaterial(requisitions, items, requisitionMap, projectMap, materialMap);
    }

    @Override
    public ProjectDashboardExpenseRespVO getExpense() {
        List<ProjectCostApplyDO> costApplies = ProjectDashboardCommon.emptyIfNull(
                projectCostApplyMapper.selectListForDashboardExpense(
                        ProjectApprovalStatusEnum.CONFIRMED.getStatus()));
        List<ProjectCostLedgerDO> outsourcingExpenses = outsourcingExpenseAssembler.selectExpenses(
                ProjectDashboardCommon.emptyIfNull(projectCostLedgerMapper.selectListForDashboardCostStructure()));
        List<Long> projectIds = financeAssembler.collectExpenseProjectIds(costApplies);
        outsourcingExpenses.stream().map(ProjectCostLedgerDO::getProjectId).filter(java.util.Objects::nonNull)
                .forEach(projectIds::add);
        Map<Long, ProjectBaseDO> projectMap = selectProjectMap(projectIds,
                projectBaseMapper::selectListForDashboardExpenseProjects);
        return outsourcingExpenseAssembler.append(financeAssembler.buildExpense(costApplies, projectMap),
                outsourcingExpenses, projectMap);
    }

    @Override
    public ProjectDashboardOverdueRespVO getOverdueProjects() {
        LocalDate today = LocalDate.now();
        return projectAssembler.buildOverdueProjects(withAcceptanceProgress(
                projectBaseMapper.selectListForDashboardOverdueProjects(today)), today);
    }

    @Override
    public ProjectDashboardAiInsightsRespVO getAiInsights() {
        return aiInsightsAssembler.buildAiInsights(ProjectDashboardCommon.emptyIfNull(
                projectAiAnalysisResultMapper.selectListForDashboardAiInsights(AI_INSIGHT_LIMIT)));
    }

    @Override
    public ProjectDashboardReworkRespVO getReworkStats() {
        return reworkAssembler.buildReworkStats(
                ProjectDashboardCommon.emptyIfNull(projectAcceptanceRecordMapper.selectList()),
                ProjectDashboardCommon.emptyIfNull(projectReworkRecordMapper.selectList()),
                ProjectDashboardCommon.emptyIfNull(projectBaseMapper.selectListForDashboardSummary()));
    }

    @Override
    public ProjectDashboardCapacityRespVO getCapacityStats() {
        return capacityAssembler.buildCapacity(
                ProjectDashboardCommon.emptyIfNull(projectProcessTaskMapper.selectListForDashboardSummary()),
                ProjectDashboardCommon.emptyIfNull(projectWorkReportMapper.selectListForDashboardWorkHours(
                        ProjectWorkReportStatusEnum.NORMAL.getStatus())));
    }

    @Override
    public ProjectDashboardCustomerTrendRespVO getCustomerTrend() {
        return customerTrendAssembler.buildCustomerTrend(
                ProjectDashboardCommon.emptyIfNull(projectBaseMapper.selectListForDashboardSummary()),
                ProjectDashboardCommon.emptyIfNull(projectReceiptRecordMapper.selectListForDashboardReceiptTrend(
                        ProjectApprovalStatusEnum.APPROVED.getStatus())));
    }

    @Override
    public ProjectDashboardMonthlyCutoffRespVO getMonthlyCutoff(LocalDate asOfDate) {
        LocalDate effectiveAsOfDate = asOfDate == null
                ? monthlyCutoffAssembler.resolveDefaultAsOfDate(LocalDate.now()) : asOfDate;
        return monthlyCutoffAssembler.buildMonthlyCutoff(
                ProjectDashboardCommon.emptyIfNull(projectBaseMapper.selectListForDashboardSummary()),
                ProjectDashboardCommon.emptyIfNull(projectReceiptRecordMapper.selectListForDashboardReceiptTrend(
                        ProjectApprovalStatusEnum.APPROVED.getStatus())), effectiveAsOfDate);
    }

    /** 只转换本次查询对象的展示进度，不写回数据库中的生产进度。 */
    private List<ProjectBaseDO> withAcceptanceProgress(List<ProjectBaseDO> queriedProjects) {
        List<ProjectBaseDO> projects = ProjectDashboardCommon.emptyIfNull(queriedProjects);
        Map<Long, BigDecimal> quantities = projectAcceptanceProgressQuery.qualifiedQuantities(projects.stream()
                .map(ProjectBaseDO::getId).collect(Collectors.toList()));
        for (ProjectBaseDO project : projects) {
            project.setProgressPercent(projectAcceptanceProgressQuery.calculate(project.getId(),
                    project.getProductQty(), quantities.getOrDefault(project.getId(), BigDecimal.ZERO)));
        }
        return projects;
    }

    private Long getTodoApprovalCount(Long userId) {
        ProjectApprovalTaskPageReqVO pageReqVO = new ProjectApprovalTaskPageReqVO();
        pageReqVO.setPageNo(1);
        pageReqVO.setPageSize(1);
        PageResult<ProjectApprovalTaskRespVO> pageResult =
                projectApprovalCenterService.getTodoTaskPage(userId, pageReqVO);
        return pageResult == null ? 0L : ProjectDashboardCommon.defaultLong(pageResult.getTotal());
    }

    private Map<Long, ProjectBaseDO> selectProjectMap(List<Long> projectIds,
            Function<List<Long>, List<ProjectBaseDO>> projectSelector) {
        if (projectIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return ProjectDashboardCommon.emptyIfNull(projectSelector.apply(projectIds)).stream()
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity(), (first, second) -> first));
    }

    private Map<Long, ProjectMaterialDO> selectMaterialMap(List<Long> materialIds) {
        if (materialIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return ProjectDashboardCommon.emptyIfNull(projectMaterialMapper.selectListForDashboardMaterials(materialIds))
                .stream()
                .collect(Collectors.toMap(ProjectMaterialDO::getId, Function.identity(), (first, second) -> first));
    }

}
