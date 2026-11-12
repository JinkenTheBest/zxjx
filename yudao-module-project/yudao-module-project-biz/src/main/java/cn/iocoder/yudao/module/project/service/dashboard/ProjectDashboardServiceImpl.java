package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionOutboundQueryMapper;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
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
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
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
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@Validated
@Slf4j
public class ProjectDashboardServiceImpl implements ProjectDashboardService {

    private static final int AI_INSIGHT_LIMIT = 20;

    private final ProjectDashboardProjectAssembler projectAssembler = new ProjectDashboardProjectAssembler();
    private final ProjectDashboardFinanceAssembler financeAssembler = new ProjectDashboardFinanceAssembler();
    private final ProjectDashboardExpenseCostAssembler expenseCostAssembler = new ProjectDashboardExpenseCostAssembler();
    private final ProjectDashboardMaterialAssembler materialAssembler = new ProjectDashboardMaterialAssembler();
    @Resource
    private ProjectDashboardMaterialCostService materialCostService;
    private final ProjectDashboardWorkHoursAssembler workHoursAssembler = new ProjectDashboardWorkHoursAssembler();
    private final ProjectDashboardWarningAssembler warningAssembler = new ProjectDashboardWarningAssembler();
    private final ProjectDashboardAiInsightsAssembler aiInsightsAssembler = new ProjectDashboardAiInsightsAssembler();
    private final ProjectDashboardReworkAssembler reworkAssembler = new ProjectDashboardReworkAssembler();
    private final ProjectDashboardCapacityAssembler capacityAssembler = new ProjectDashboardCapacityAssembler();
    private final ProjectDashboardCustomerTrendAssembler customerTrendAssembler =
            new ProjectDashboardCustomerTrendAssembler();
    private final ProjectDashboardMonthlyCutoffAssembler monthlyCutoffAssembler =
            new ProjectDashboardMonthlyCutoffAssembler();
    private final ProjectDashboardMonthlyCostAssembler monthlyCostAssembler = new ProjectDashboardMonthlyCostAssembler();

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomerAssociationService customerAssociationService;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectWorkReportQuantityService quantityService;
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectMaterialRequisitionOutboundQueryMapper materialOutboundQueryMapper;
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
        return getCostStructure(null, null);
    }

    @Override
    public ProjectDashboardCostStructureRespVO getCostStructure(LocalDate start, LocalDate endExclusive) {
        return getCostStructure(start, endExclusive, null);
    }

    @Override
    public ProjectDashboardCostStructureRespVO getCostStructure(LocalDate start, LocalDate endExclusive, Long projectId) {
        return financeAssembler.buildCostStructure(selectProjectCosts(start, endExclusive, projectId));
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
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProjectDashboardWorkHoursRespVO getWorkHours() {
        return quantityQuery("报工数量统计查询", () -> {
            List<ProjectWorkReportDO> workReports = ProjectDashboardCommon.emptyIfNull(
                    projectWorkReportMapper.selectListForDashboardWorkHours(
                            ProjectWorkReportStatusEnum.NORMAL.getStatus()));
            List<Long> taskIds = workReports.stream().map(ProjectWorkReportDO::getProcessTaskId)
                    .filter(java.util.Objects::nonNull).distinct().sorted().collect(Collectors.toList());
            List<ProjectProcessTaskDO> tasks = projectProcessTaskMapper
                    .selectQuantityFactsByAuthorizedReportTaskIds(taskIds);
            Map<Long, ProjectBaseDO> projects = selectProjectMap(workHoursAssembler.collectProjectIds(workReports),
                    projectBaseMapper::selectListForDashboardWorkHourProjects);
            return workHoursAssembler.buildWorkHours(workReports, tasks,
                    quantityService.summarizeAuthorizedTasks(tasks), projects);
        });
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, rollbackFor = Exception.class)
    public ProjectDashboardMaterialRespVO getMaterial() {
        return getMaterial(null, null);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, rollbackFor = Exception.class)
    public ProjectDashboardMaterialRespVO getMaterial(LocalDate start, LocalDate endExclusive) {
        List<ProjectMaterialRequisitionDO> requisitions = ProjectDashboardCommon.emptyIfNull(
                projectMaterialRequisitionMapper.selectListForDashboardMaterial(
                        ProjectApprovalStatusEnum.CONFIRMED.getStatus()));
        if (start != null && !requisitions.isEmpty()) {
            // 先确定原权限内的单据，再按同租户实际出库时间筛选，保留公司领料。
            List<Long> matchedIds = materialOutboundQueryMapper.selectAuthorizedIdsInOutboundPeriod(
                    TenantContextHolder.getRequiredTenantId(), materialAssembler.collectRequisitionIds(requisitions),
                    start.atStartOfDay(), endExclusive.atStartOfDay());
            java.util.Set<Long> matched = new java.util.HashSet<>(matchedIds);
            requisitions = requisitions.stream().filter(row -> matched.contains(row.getId())).collect(Collectors.toList());
        }
        List<Long> requisitionIds = materialAssembler.collectRequisitionIds(requisitions);
        List<ProjectMaterialRequisitionItemDO> items = ProjectDashboardCommon.emptyIfNull(
                projectMaterialRequisitionItemMapper.selectListByRequisitionIds(requisitionIds));
        materialCostService.fillAmounts(requisitionIds, items);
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
        return getExpense(null, null);
    }

    @Override
    public ProjectDashboardExpenseRespVO getExpense(LocalDate start, LocalDate endExclusive) {
        return getExpense(start, endExclusive, null);
    }

    @Override
    public ProjectDashboardExpenseRespVO getExpense(LocalDate start, LocalDate endExclusive, Long projectId) {
        List<ProjectCostLedgerDO> ledgers = selectProjectCosts(start, endExclusive, projectId);
        List<Long> projectIds = ledgers.stream().filter(ProjectDashboardExpenseCostAssembler::includes)
                .map(ProjectCostLedgerDO::getProjectId).filter(java.util.Objects::nonNull)
                .distinct().collect(Collectors.toList());
        Map<Long, ProjectBaseDO> projectMap = selectProjectMap(projectIds,
                projectBaseMapper::selectListForDashboardExpenseProjects);
        return expenseCostAssembler.build(ledgers, projectMap);
    }

    // 保留原台账查询的数据权限，在分类和汇总之前按项目精确筛选。
    private List<ProjectCostLedgerDO> selectProjectCosts(LocalDate start, LocalDate endExclusive, Long projectId) {
        List<ProjectCostLedgerDO> rows = ProjectDashboardCommon.emptyIfNull(start == null
                ? projectCostLedgerMapper.selectListForDashboardCostStructure()
                : projectCostLedgerMapper.selectListForDashboardCostPeriod(start, endExclusive));
        return projectId == null ? rows : rows.stream()
                .filter(row -> projectId.equals(row.getProjectId())).collect(Collectors.toList());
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
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProjectDashboardCapacityRespVO getCapacityStats() {
        return quantityQuery("工序数量统计查询", () -> {
            List<ProjectProcessTaskDO> tasks = ProjectDashboardCommon.emptyIfNull(
                    projectProcessTaskMapper.selectListForDashboardSummary());
            List<ProjectWorkReportDO> reports = ProjectDashboardCommon.emptyIfNull(
                    projectWorkReportMapper.selectListForDashboardWorkHours(
                            ProjectWorkReportStatusEnum.NORMAL.getStatus()));
            Map<Long, ProjectBaseDO> projects = selectProjectMap(tasks.stream()
                    .map(ProjectProcessTaskDO::getProjectId).distinct().collect(Collectors.toList()),
                    projectBaseMapper::selectListForDashboardWorkHourProjects);
            return capacityAssembler.buildCapacity(tasks, reports,
                    quantityService.summarizeAuthorizedTasks(tasks), projects);
        });
    }

    private <T> T quantityQuery(String node, Supplier<T> query) {
        try {
            return query.get();
        } catch (ServiceException ex) {
            log.warn("{}失败：{}", node, ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            log.error("{}失败：数量事实读取异常", node, ex);
            throw invalidParamException(node + "失败，请重试或联系管理员核对");
        }
    }

    @Override
    public ProjectDashboardCustomerTrendRespVO getCustomerTrend() {
        List<ProjectBaseDO> projects = projectBaseMapper.selectListForDashboardSummary();
        customerAssociationService.fillProjectNames(projects);
        return customerTrendAssembler.buildCustomerTrend(
                projects,
                ProjectDashboardCommon.emptyIfNull(projectReceiptRecordMapper.selectListForDashboardReceiptTrend(
                        ProjectApprovalStatusEnum.APPROVED.getStatus())));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProjectDashboardMonthlyCutoffRespVO getMonthlyCutoff(LocalDate asOfDate) {
        LocalDate effectiveAsOfDate = asOfDate == null
                ? monthlyCutoffAssembler.resolveDefaultAsOfDate(LocalDate.now()) : asOfDate;
        List<ProjectBaseDO> projects = ProjectDashboardCommon.emptyIfNull(projectBaseMapper.selectListForDashboardSummary());
        customerAssociationService.fillProjectNames(projects);
        ProjectDashboardMonthlyCutoffRespVO cutoff = monthlyCutoffAssembler.buildMonthlyCutoff(projects,
                ProjectDashboardCommon.emptyIfNull(projectReceiptRecordMapper.selectListForDashboardReceiptTrend(
                        ProjectApprovalStatusEnum.APPROVED.getStatus())), effectiveAsOfDate);
        LocalDate monthStart = effectiveAsOfDate.withDayOfMonth(1);
        return monthlyCostAssembler.append(cutoff, projects, ProjectDashboardCommon.emptyIfNull(
                projectCostLedgerMapper.selectListForDashboardCostPeriod(monthStart, monthStart.plusMonths(1))));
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
