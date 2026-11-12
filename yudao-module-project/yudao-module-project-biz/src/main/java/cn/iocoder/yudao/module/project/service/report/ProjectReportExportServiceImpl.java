package cn.iocoder.yudao.module.project.service.report;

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
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_CODE_UNSUPPORTED;

@Service
@Validated
public class ProjectReportExportServiceImpl implements ProjectReportExportService {

    private static final String SHEET_NAME = "数据";

    @Resource
    private ProjectDashboardService projectDashboardService;

    @Resource
    private AdminUserApi adminUserApi;

    @Resource
    private DeptApi deptApi;

    @Override
    public ProjectReportExportResult exportReport(ProjectReportExportReqVO reqVO) {
        String reportCode = normalizeReportCode(reqVO == null ? null : reqVO.getReportCode());
        ProjectReportMonthRange period = ProjectReportMonthRange.of(reportCode,
                reqVO == null ? null : reqVO.getStartMonth(), reqVO == null ? null : reqVO.getEndMonth());
        Long projectId = reqVO == null ? null : reqVO.getProjectId();
        if (projectId != null && (projectId <= 0 || !("expense".equals(reportCode) || "cost_structure".equals(reportCode)))) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400, "报表项目筛选：项目无效或当前报表不支持选择项目");
        }
        switch (reportCode) {
            case "project_progress":
                return new ProjectReportExportResult("项目进度.xls", SHEET_NAME, buildProjectProgressRows());
            case "project_status":
                return new ProjectReportExportResult("项目状态.xls", SHEET_NAME, buildProjectStatusRows());
            case "project_rank":
                return new ProjectReportExportResult("项目排行.xls", SHEET_NAME, buildProjectRankRows());
            case "profit_rank":
                return new ProjectReportExportResult("利润排行.xls", SHEET_NAME, buildProfitRankRows());
            case "work_hours":
                return new ProjectReportExportResult("报工统计.xls", SHEET_NAME, buildWorkHoursRows());
            case "material":
                return new ProjectReportExportResult("领料统计.xls", SHEET_NAME, buildMaterialRows(period));
            case "expense":
                return new ProjectReportExportResult("费用统计.xls", SHEET_NAME, buildExpenseRows(period, projectId));
            case "cost_structure":
                return new ProjectReportExportResult("成本结构.xls", SHEET_NAME, buildCostStructureRows(period, projectId));
            case "receipt_trend":
                return new ProjectReportExportResult("回款趋势.xls", SHEET_NAME, buildReceiptTrendRows());
            case "overdue_projects":
                return new ProjectReportExportResult("逾期项目.xls", SHEET_NAME, buildOverdueProjectRows());
            case "warning_list":
                return new ProjectReportExportResult("库存预警.xls", SHEET_NAME, buildWarningListRows());
            case "rework_stats":
                return new ProjectReportExportResult("返工统计.xls", SHEET_NAME, buildReworkStatsRows());
            case "capacity_stats":
                return new ProjectReportExportResult("工序生产统计.xls", SHEET_NAME, buildCapacityStatsRows());
            case "customer_trend":
                return new ProjectReportExportResult("客户趋势.xls", SHEET_NAME, buildCustomerTrendRows());
            case "monthly_cutoff":
                return new ProjectReportExportResult("月度25日快照.xls", SHEET_NAME,
                        buildMonthlyCutoffRows(reqVO == null ? null : reqVO.getAsOfDate()));
            default:
                throw exception(REPORT_CODE_UNSUPPORTED);
        }
    }

    private List<ProjectReportExportRowRespVO> buildProjectProgressRows() {
        ProjectDashboardProgressRespVO progress = projectDashboardService.getProjectProgress();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(progress.getProgressBuckets()).forEach(bucket -> rows.add(row("项目进度", "进度区间")
                .setItemName(bucket.getLabel())
                .setMetricName("项目数量")
                .setMetricValue(value(bucket.getCount()))
                .setAttributes(attributes("project_count", bucket.getCount()))));
        emptyIfNull(progress.getStatusDistribution()).forEach(status -> rows.add(row("项目进度", "项目状态")
                .setItemName(projectStatusName(status.getStatus()))
                .setMetricName("项目数量")
                .setMetricValue(value(status.getCount()))
                .setAttributes(attributes("status", projectStatusName(status.getStatus()),
                        "project_count", status.getCount()))));
        emptyIfNull(progress.getProjectProgressList()).forEach(project -> rows.add(row("项目进度", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setBizDate(project.getPlanFinishDate())
                .setMetricName("进度百分比")
                .setMetricValue(value(project.getProgressPercent()))
                .setMetricUnit("%")
                .setRemark("状态: " + projectStatusName(project.getStatus()))
                .setAttributes(attributes("status", projectStatusName(project.getStatus()),
                        "progress_percent", project.getProgressPercent(),
                        "plan_finish_date", project.getPlanFinishDate()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildProjectStatusRows() {
        ProjectDashboardProjectStatusRespVO projectStatus = projectDashboardService.getProjectStatus();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(projectStatus.getStatusDistributionList()).forEach(status -> rows.add(row("项目状态", "项目状态")
                .setItemName(projectStatusName(status.getStatus()))
                .setMetricName("项目数量")
                .setMetricValue(value(status.getCount()))
                .setRemark("项目总数: " + value(projectStatus.getTotalProjectCount()))
                .setAttributes(attributes("status", projectStatusName(status.getStatus()),
                        "project_count", status.getCount(), "total_project_count",
                        projectStatus.getTotalProjectCount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildProjectRankRows() {
        ProjectDashboardProjectRankRespVO projectRank = projectDashboardService.getProjectRank();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(projectRank.getRankList()).forEach(project -> rows.add(row("项目排行", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setBizDate(project.getPlanFinishDate())
                .setMetricName("进度百分比")
                .setMetricValue(value(project.getProgressPercent()))
                .setMetricUnit("%")
                .setRemark("状态: " + projectStatusName(project.getStatus()))
                .setAttributes(attributes("status", projectStatusName(project.getStatus()),
                        "progress_percent", project.getProgressPercent(),
                        "plan_finish_date", project.getPlanFinishDate()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildProfitRankRows() {
        ProjectDashboardProfitRankRespVO profitRank = projectDashboardService.getProfitRank();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(profitRank.getRankList()).forEach(project -> rows.add(row("利润排行", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setMetricName("利润金额")
                .setMetricValue(value(project.getProfitAmount()))
                .setMetricUnit("元")
                .setRemark("项目金额: " + value(project.getContractAmount())
                        + ", 回款金额: " + value(project.getReceivedAmount())
                        + ", 成本金额: " + value(project.getTotalCostAmount())
                        + ", 利润率: " + value(project.getProfitRate()))
                .setAttributes(attributes("contract_amount", project.getContractAmount(),
                        "received_amount", project.getReceivedAmount(),
                        "total_cost_amount", project.getTotalCostAmount(),
                        "profit_amount", project.getProfitAmount(), "profit_rate", project.getProfitRate()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildWorkHoursRows() {
        ProjectDashboardWorkHoursRespVO workHours = projectDashboardService.getWorkHours();
        List<Long> deptIds = emptyIfNull(workHours.getDeptWorkHoursList()).stream()
                .map(ProjectDashboardWorkHoursRespVO.DeptWorkHoursRespVO::getDeptId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> userIds = emptyIfNull(workHours.getUserWorkHoursList()).stream()
                .map(ProjectDashboardWorkHoursRespVO.UserWorkHoursRespVO::getUserId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> deptNames = deptIds.isEmpty() ? Collections.emptyMap()
                : deptApi.getDeptMap(deptIds).values().stream().filter(dept -> StringUtils.hasText(dept.getName()))
                .collect(Collectors.toMap(DeptRespDTO::getId, DeptRespDTO::getName));
        Map<Long, String> userNames = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds).values().stream().filter(user -> StringUtils.hasText(user.getNickname()))
                .collect(Collectors.toMap(AdminUserRespDTO::getId, AdminUserRespDTO::getNickname));
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(workHours.getProjectWorkHoursList()).forEach(project -> rows.add(quantityRow("报工统计", "项目", project)));
        emptyIfNull(workHours.getDeptWorkHoursList()).forEach(dept -> {
            String name = deptNames.getOrDefault(dept.getDeptId(), dept.getDeptId() == null ? "" : "名称不可用");
            ProjectReportExportRowRespVO row = quantityRow("报工统计", "部门", dept).setItemName(name);
            row.getAttributes().put("department_name", name);
            rows.add(row);
        });
        emptyIfNull(workHours.getUserWorkHoursList()).forEach(user -> {
            String name = userNames.getOrDefault(user.getUserId(), user.getUserId() == null ? "" : "名称不可用");
            ProjectReportExportRowRespVO row = quantityRow("报工统计", "人员", user).setItemName(name);
            row.getAttributes().put("user_name", name);
            rows.add(row);
        });
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildMaterialRows(ProjectReportMonthRange period) {
        ProjectDashboardMaterialRespVO material = period.getStart() == null ? projectDashboardService.getMaterial()
                : projectDashboardService.getMaterial(period.getStart(), period.getEndExclusive());
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(material.getProjectMaterialList()).forEach(project -> rows.add(row("领料统计", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setMetricName("领料金额")
                .setMetricValue(value(project.getAmount()))
                .setMetricUnit("元")
                .setRemark("数量: " + value(project.getQuantity())
                        + ", 申请单数量: " + value(project.getRequisitionCount())
                        + ", 明细数量: " + value(project.getItemCount()))
                .setAttributes(attributes("quantity", project.getQuantity(), "amount", project.getAmount(),
                        "requisition_count", project.getRequisitionCount(), "item_count", project.getItemCount()))));
        emptyIfNull(material.getMaterialList()).forEach(item -> rows.add(row("领料统计", "物料")
                .setItemName(defaultString(item.getMaterialCode()) + " " + defaultString(item.getMaterialName()))
                .setMetricName("领料金额")
                .setMetricValue(value(item.getAmount()))
                .setMetricUnit("元")
                .setRemark("规格: " + defaultString(item.getSpecModel())
                        + ", 数量: " + value(item.getQuantity())
                        + " " + defaultString(item.getUnit())
                        + ", 明细数量: " + value(item.getItemCount()))
                .setAttributes(attributes("material_code", item.getMaterialCode(),
                        "material_name", item.getMaterialName(), "spec_model", item.getSpecModel(),
                        "unit", item.getUnit(), "quantity", item.getQuantity(), "amount", item.getAmount(),
                        "item_count", item.getItemCount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildExpenseRows(ProjectReportMonthRange period, Long projectId) {
        ProjectDashboardExpenseRespVO expense = projectId != null ? projectDashboardService.getExpense(period.getStart(), period.getEndExclusive(), projectId)
                : period.getStart() == null ? projectDashboardService.getExpense()
                : projectDashboardService.getExpense(period.getStart(), period.getEndExclusive());
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(expense.getProjectExpenseList()).forEach(project -> rows.add(row("费用统计", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setMetricName("费用金额")
                .setMetricValue(value(project.getAmount()))
                .setMetricUnit("元")
                .setRemark("申请单数量: " + value(project.getApplyCount()))
                .setAttributes(attributes("amount", project.getAmount(), "apply_count", project.getApplyCount()))));
        emptyIfNull(expense.getCostTypeExpenseList()).forEach(costType -> rows.add(row("费用统计", "费用类型")
                .setItemName(costType.getCostType())
                .setMetricName("费用金额")
                .setMetricValue(value(costType.getAmount()))
                .setMetricUnit("元")
                .setRemark("申请单数量: " + value(costType.getApplyCount()))
                .setAttributes(attributes("cost_type", costType.getCostType(), "amount", costType.getAmount(),
                        "apply_count", costType.getApplyCount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildCostStructureRows(ProjectReportMonthRange period, Long projectId) {
        ProjectDashboardCostStructureRespVO costStructure = projectId != null ? projectDashboardService.getCostStructure(period.getStart(), period.getEndExclusive(), projectId)
                : period.getStart() == null ? projectDashboardService.getCostStructure()
                : projectDashboardService.getCostStructure(period.getStart(), period.getEndExclusive());
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(costStructure.getCostTypeStructureList()).forEach(item -> rows.add(row("成本结构", "成本类型")
                .setItemName(item.getStructureType())
                .setMetricName("成本金额")
                .setMetricValue(value(item.getAmount()))
                .setMetricUnit("元")
                .setRemark("台账数量: " + value(item.getLedgerCount()))
                .setAttributes(attributes("cost_type", item.getStructureType(), "amount", item.getAmount(),
                        "ledger_count", item.getLedgerCount()))));
        emptyIfNull(costStructure.getSourceTypeStructureList()).forEach(item -> rows.add(row("成本结构", "来源类型")
                .setItemName(item.getStructureType())
                .setMetricName("成本金额")
                .setMetricValue(value(item.getAmount()))
                .setMetricUnit("元")
                .setRemark("台账数量: " + value(item.getLedgerCount()))
                .setAttributes(attributes("source_type", item.getStructureType(), "amount", item.getAmount(),
                        "ledger_count", item.getLedgerCount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildReceiptTrendRows() {
        ProjectDashboardReceiptTrendRespVO receiptTrend = projectDashboardService.getReceiptTrend();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(receiptTrend.getTrendList()).forEach(item -> rows.add(row("回款趋势", "日期")
                .setBizDate(item.getReceiptDate())
                .setMetricName("回款金额")
                .setMetricValue(value(item.getReceiptAmount()))
                .setMetricUnit("元")
                .setRemark("回款数量: " + value(item.getReceiptCount())
                        + ", 总回款金额: " + value(receiptTrend.getTotalReceiptAmount())
                        + ", 总回款数量: " + value(receiptTrend.getTotalReceiptCount()))
                .setAttributes(attributes("receipt_date", item.getReceiptDate(),
                        "receipt_amount", item.getReceiptAmount(), "receipt_count", item.getReceiptCount(),
                        "total_receipt_amount", receiptTrend.getTotalReceiptAmount(),
                        "total_receipt_count", receiptTrend.getTotalReceiptCount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildOverdueProjectRows() {
        ProjectDashboardOverdueRespVO overdueProjects = projectDashboardService.getOverdueProjects();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(overdueProjects.getOverdueProjectList()).forEach(project -> rows.add(row("逾期项目", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setBizDate(project.getPlanFinishDate())
                .setMetricName("逾期天数")
                .setMetricValue(value(project.getOverdueDays()))
                .setMetricUnit("天")
                .setRemark("状态: " + projectStatusName(project.getStatus())
                        + ", 进度: " + value(project.getProgressPercent()))
                .setAttributes(attributes("status", projectStatusName(project.getStatus()),
                        "progress_percent", project.getProgressPercent(),
                        "plan_finish_date", project.getPlanFinishDate(), "overdue_days", project.getOverdueDays()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildWarningListRows() {
        ProjectDashboardWarningListRespVO warningList = projectDashboardService.getWarningList();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(warningList.getWarningList()).forEach(item -> rows.add(row("库存预警", "物料")
                .setItemName(defaultString(item.getMaterialCode()) + " " + defaultString(item.getMaterialName()))
                .setMetricName("库存缺口")
                .setMetricValue(value(item.getStockGap()))
                .setMetricUnit(defaultString(item.getUnit()))
                .setRemark("预警等级: " + warningLevelName(item.getWarningLevel())
                        + ", 原因: " + warningReasonName(item.getWarningReason())
                        + ", 当前库存: " + value(item.getCurrentStock())
                        + ", 可用库存: " + value(item.getAvailableStock())
                        + ", 安全库存: " + value(item.getSafeStock())
                        + ", 规格: " + defaultString(item.getSpecModel()))
                .setAttributes(attributes("material_code", item.getMaterialCode(),
                        "material_name", item.getMaterialName(), "spec_model", item.getSpecModel(),
                        "unit", item.getUnit(), "warning_level", warningLevelName(item.getWarningLevel()),
                        "warning_reason", warningReasonName(item.getWarningReason()),
                        "current_stock", item.getCurrentStock(), "available_stock", item.getAvailableStock(),
                        "safe_stock", item.getSafeStock(), "stock_gap", item.getStockGap()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildReworkStatsRows() {
        ProjectDashboardReworkRespVO rework = projectDashboardService.getReworkStats();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        rows.add(row("返工统计", "汇总")
                .setMetricName("返工项目率")
                .setMetricValue(value(rework.getReworkRate()))
                .setRemark("已初验项目: " + value(rework.getAcceptedProjectCount())
                        + ", 返工项目: " + value(rework.getReworkedProjectCount())
                        + ", 初验记录: " + value(rework.getInitialAcceptanceCount())
                        + ", 初验批次数量: " + value(rework.getInitialBatchQty())
                        + ", 合格数量: " + value(rework.getQualifiedQty())
                        + ", 不合格数量: " + value(rework.getUnqualifiedQty())
                        + ", 不合格数量率: " + value(rework.getUnqualifiedQtyRate())
                        + ", 返工记录: " + value(rework.getReworkRecordCount())
                        + ", 活跃返工: " + value(rework.getActiveReworkRecordCount())
                        + ", 完成返工: " + value(rework.getCompletedReworkCount())
                        + ", 最大轮次: " + (rework.getMaxRoundNo() == null ? "" : rework.getMaxRoundNo())
                        + ", 返工成本: " + value(rework.getReworkCostAmount()))
                .setAttributes(attributes("accepted_project_count", rework.getAcceptedProjectCount(),
                        "reworked_project_count", rework.getReworkedProjectCount(), "rework_rate", rework.getReworkRate(),
                        "rework_count", rework.getReworkRecordCount(),
                        "active_count", rework.getActiveReworkRecordCount(),
                        "completed_count", rework.getCompletedReworkCount(),
                        "rework_cost_amount", rework.getReworkCostAmount())));
        emptyIfNull(rework.getProjectReworkList()).forEach(project -> rows.add(row("返工统计", "项目")
                .setProjectCode(project.getProjectCode())
                .setProjectName(project.getProjectName())
                .setMetricName("返工成本")
                .setMetricValue(value(project.getReworkCostAmount()))
                .setMetricUnit("元")
                .setRemark("返工轮次: " + value(project.getReworkRecordCount())
                        + ", 最大轮次: " + (project.getMaxRoundNo() == null ? "" : project.getMaxRoundNo())
                        + ", 初验不合格数量: " + value(project.getInitialUnqualifiedQty())
                        + ", 最新状态: " + reworkStatusName(project.getLatestStatus())
                        + ", 返工项目率: " + value(rework.getReworkRate()))
                .setAttributes(attributes("rework_count", project.getReworkRecordCount(),
                        "latest_status", reworkStatusName(project.getLatestStatus()),
                        "rework_cost_amount", project.getReworkCostAmount()))));
        emptyIfNull(rework.getStatusList()).forEach(status -> rows.add(row("返工统计", "返工状态")
                .setItemName(reworkStatusName(status.getStatus()))
                .setMetricName("返工记录数")
                .setMetricValue(value(status.getReworkRecordCount()))
                .setRemark("返工成本: " + value(status.getReworkCostAmount()))
                .setAttributes(attributes("latest_status", reworkStatusName(status.getStatus()),
                        "rework_count", status.getReworkRecordCount(),
                        "rework_cost_amount", status.getReworkCostAmount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildCapacityStatsRows() {
        ProjectDashboardCapacityRespVO capacity = projectDashboardService.getCapacityStats();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(capacity.getProcessList()).forEach(process -> {
            ProjectReportExportRowRespVO row = quantityRow("工序生产统计", "工序", process);
            row.getAttributes().put("task_count", process.getTaskCount());
            row.getAttributes().put("finished_task_count", process.getFinishedTaskCount());
            rows.add(row);
        });
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildCustomerTrendRows() {
        ProjectDashboardCustomerTrendRespVO trend = projectDashboardService.getCustomerTrend();
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        emptyIfNull(trend.getTrendList()).forEach(item -> rows.add(row("客户趋势", "客户/日期")
                .setBizDate(item.getReceiptDate())
                .setItemName(item.getCustomerName())
                .setMetricName("回款金额")
                .setMetricValue(value(item.getReceiptAmount()))
                .setMetricUnit("元")
                .setRemark("回款数量: " + value(item.getReceiptCount()))
                .setAttributes(attributes("receipt_date", item.getReceiptDate(),
                          "customer_id", item.getCustomerId(), "customer_name", item.getCustomerName(), "receipt_amount", item.getReceiptAmount(),
                        "receipt_count", item.getReceiptCount()))));
        return rows;
    }

    private List<ProjectReportExportRowRespVO> buildMonthlyCutoffRows(java.time.LocalDate asOfDate) {
        ProjectDashboardMonthlyCutoffRespVO cutoff = projectDashboardService.getMonthlyCutoff(asOfDate);
        String periodRemark = "期间: " + cutoff.getPeriodStart() + " 至 " + cutoff.getPeriodEnd()
                + ", 模式: " + reconstructionModeName(cutoff.getReconstructionMode());
        List<ProjectReportExportRowRespVO> rows = new ArrayList<>();
        rows.add(row("月度25日快照", "截止日")
                .setBizDate(cutoff.getAsOfDate())
                .setMetricName("订单项目数")
                .setMetricValue(value(cutoff.getOrderProjectCount()))
                .setRemark(periodRemark + ", 订单金额: " + value(cutoff.getOrderAmount()))
                .setAttributes(attributes("period_start", cutoff.getPeriodStart(), "period_end", cutoff.getPeriodEnd(),
                        "reconstruction_mode", reconstructionModeName(cutoff.getReconstructionMode()),
                        "order_project_count", cutoff.getOrderProjectCount(), "order_amount", cutoff.getOrderAmount())));
        rows.add(row("月度25日快照", "截止日")
                .setBizDate(cutoff.getAsOfDate())
                .setMetricName("已审批回款金额")
                .setMetricValue(value(cutoff.getApprovedReceiptAmount()))
                .setMetricUnit("元")
                .setRemark(periodRemark)
                .setAttributes(attributes("period_start", cutoff.getPeriodStart(), "period_end", cutoff.getPeriodEnd(),
                        "reconstruction_mode", reconstructionModeName(cutoff.getReconstructionMode()),
                        "approved_receipt_amount", cutoff.getApprovedReceiptAmount())));
        rows.add(row("月度25日快照", "截止日")
                .setBizDate(cutoff.getAsOfDate())
                .setMetricName("已审批回款笔数")
                .setMetricValue(value(cutoff.getApprovedReceiptCount()))
                .setRemark(periodRemark)
                .setAttributes(attributes("period_start", cutoff.getPeriodStart(), "period_end", cutoff.getPeriodEnd(),
                        "reconstruction_mode", reconstructionModeName(cutoff.getReconstructionMode()),
                        "approved_receipt_count", cutoff.getApprovedReceiptCount())));
        if (cutoff.getMonthlyProjectCostAmount() == null || cutoff.getCostPeriodStart() == null
                || cutoff.getCostPeriodEnd() == null || cutoff.getMonthlyProjectCosts() == null
                || cutoff.getMonthlyCustomerCosts() == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "月度成本报表失败：自然月成本数据不完整，请重试");
        }
        String costRemark = "自然月：" + cutoff.getCostPeriodStart() + " 至 " + cutoff.getCostPeriodEnd();
        rows.add(row("月度经营快照", "自然月成本").setBizDate(cutoff.getAsOfDate()).setMetricName("项目成本合计")
                .setMetricValue(value(cutoff.getMonthlyProjectCostAmount())).setMetricUnit("元").setRemark(costRemark)
                .setAttributes(attributes("period_start", cutoff.getCostPeriodStart(), "period_end", cutoff.getCostPeriodEnd(),
                        "amount", value(cutoff.getMonthlyProjectCostAmount()), "monthly_project_cost", value(cutoff.getMonthlyProjectCostAmount()))));
        cutoff.getMonthlyProjectCosts().forEach(project -> rows.add(row("月度经营快照", "项目成本")
                .setProjectCode(project.getProjectCode()).setProjectName(project.getProjectName())
                .setBizDate(cutoff.getAsOfDate()).setMetricName("项目成本").setMetricValue(value(project.getAmount()))
                .setMetricUnit("元").setRemark(costRemark)
                .setAttributes(attributes("customer_name", project.getCustomerName(), "amount", value(project.getAmount()),
                        "period_start", cutoff.getCostPeriodStart(), "period_end", cutoff.getCostPeriodEnd()))));
        cutoff.getMonthlyCustomerCosts().forEach(customer -> rows.add(row("月度经营快照", "客户成本")
                .setBizDate(cutoff.getAsOfDate()).setItemName(customer.getCustomerName())
                .setMetricName("客户成本").setMetricValue(value(customer.getAmount())).setMetricUnit("元").setRemark(costRemark)
                .setAttributes(attributes("customer_name", customer.getCustomerName(), "amount", value(customer.getAmount()),
                        "period_start", cutoff.getCostPeriodStart(), "period_end", cutoff.getCostPeriodEnd()))));
        return rows;
    }

    private ProjectReportExportRowRespVO quantityRow(String reportName, String dimension,
            ProjectDashboardWorkHoursRespVO.TaskQuantityRespVO task) {
        return row(reportName, dimension).setProjectCode(task.getProjectCode()).setProjectName(task.getProjectName())
                .setItemName(task.getProcessName()).setMetricName("本组已报量")
                .setMetricValue(task.getGroupReportedQty() == null ? null : task.getGroupReportedQty().toPlainString())
                .setRemark(task.getQuantityError())
                .setAttributes(attributes("project_id", task.getProjectId() == null ? null : task.getProjectId().toString(),
                        "project_code", task.getProjectCode(), "project_name", task.getProjectName(),
                        "process_task_id", task.getProcessTaskId() == null ? null : task.getProcessTaskId().toString(),
                        "process_code", task.getProcessCode(), "process_name", task.getProcessName(),
                        "target_qty", quantityValue(task.getTargetQty()), "group_reported_qty", quantityValue(task.getGroupReportedQty()),
                        "task_reported_qty", quantityValue(task.getTaskReportedQty()),
                        "task_progress_percent", quantityValue(task.getTaskProgressPercent()),
                        "quantity_error", task.getQuantityError(), "report_count", task.getReportCount()));
    }

    private String quantityValue(BigDecimal quantity) {
        return quantity == null ? null : quantity.toPlainString();
    }

    private ProjectReportExportRowRespVO row(String reportName, String dimension) {
        return new ProjectReportExportRowRespVO()
                .setReportName(reportName)
                .setDimension(dimension);
    }

    private String normalizeReportCode(String reportCode) {
        return reportCode == null ? "" : reportCode.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private String value(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private String value(Long value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }

    private Map<String, Object> attributes(Object... keyValues) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int index = 0; index + 1 < keyValues.length; index += 2) {
            values.put(String.valueOf(keyValues[index]), keyValues[index + 1]);
        }
        return values;
    }

    private String projectStatusName(String status) {
        if (!StringUtils.hasText(status)) return "";
        return Arrays.stream(ProjectMainStatusEnum.values()).filter(item -> item.getStatus().equals(status))
                .map(ProjectMainStatusEnum::getName).findFirst().orElse("未知状态");
    }

    private String reworkStatusName(String status) {
        if (!StringUtils.hasText(status)) return "";
        return Arrays.stream(ProjectReworkStatusEnum.values()).filter(item -> item.getStatus().equals(status))
                .map(ProjectReworkStatusEnum::getName).findFirst().orElse("未知状态");
    }

    private String warningLevelName(String level) {
        if (!StringUtils.hasText(level)) return "";
        switch (level) {
            case "high": return "高";
            case "medium": return "中";
            case "low": return "低";
            default: return "未知等级";
        }
    }

    private String warningReasonName(String reason) {
        if (!StringUtils.hasText(reason)) return "";
        switch (reason) {
            case "available_stock_below_safe_stock": return "可用库存低于安全库存";
            case "available_stock_near_safe_stock": return "可用库存接近安全库存";
            default: return "未知原因";
        }
    }

    private String reconstructionModeName(String mode) {
        if (!StringUtils.hasText(mode)) return "";
        return "current_state_approximation".equals(mode) ? "按当前状态近似重建" : "未知模式";
    }

    private <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

}
