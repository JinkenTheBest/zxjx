package cn.iocoder.yudao.module.project.controller.admin.dashboard;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project dashboard")
@RestController
@RequestMapping("/project/dashboard")
@Validated
public class ProjectDashboardController {

    @Resource
    private ProjectDashboardService projectDashboardService;

    @GetMapping("/summary")
    @Operation(summary = "Get project dashboard summary cards")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardSummaryRespVO> getSummary() {
        return success(projectDashboardService.getSummary(getLoginUserId()));
    }

    @GetMapping("/project-progress")
    @Operation(summary = "Get project dashboard progress chart")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardProgressRespVO> getProjectProgress() {
        return success(projectDashboardService.getProjectProgress());
    }

    @GetMapping("/project-status")
    @Operation(summary = "Get project dashboard status distribution")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardProjectStatusRespVO> getProjectStatus() {
        return success(projectDashboardService.getProjectStatus());
    }

    @GetMapping("/project-rank")
    @Operation(summary = "Get project dashboard progress rank")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardProjectRankRespVO> getProjectRank() {
        return success(projectDashboardService.getProjectRank());
    }

    @GetMapping("/profit-rank")
    @Operation(summary = "Get project dashboard profit rank")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardProfitRankRespVO> getProfitRank() {
        return success(projectDashboardService.getProfitRank());
    }

    @GetMapping("/cost-structure")
    @Operation(summary = "Get project dashboard cost structure")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardCostStructureRespVO> getCostStructure() {
        return success(projectDashboardService.getCostStructure());
    }

    @GetMapping("/receipt-trend")
    @Operation(summary = "Get project dashboard receipt trend")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardReceiptTrendRespVO> getReceiptTrend() {
        return success(projectDashboardService.getReceiptTrend());
    }

    @GetMapping("/warning-list")
    @Operation(summary = "Get project dashboard inventory warning list")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardWarningListRespVO> getWarningList() {
        return success(projectDashboardService.getWarningList());
    }

    @GetMapping("/work-hours")
    @Operation(summary = "Get project dashboard work-hour statistics")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardWorkHoursRespVO> getWorkHours() {
        return success(projectDashboardService.getWorkHours());
    }

    @GetMapping("/material")
    @Operation(summary = "Get project dashboard material requisition statistics")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardMaterialRespVO> getMaterial() {
        return success(projectDashboardService.getMaterial());
    }

    @GetMapping("/expense")
    @Operation(summary = "Get project dashboard expense statistics")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardExpenseRespVO> getExpense() {
        return success(projectDashboardService.getExpense());
    }

    @GetMapping("/overdue-projects")
    @Operation(summary = "Get project dashboard overdue projects")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardOverdueRespVO> getOverdueProjects() {
        return success(projectDashboardService.getOverdueProjects());
    }

    @GetMapping("/ai-insights")
    @Operation(summary = "Get project dashboard AI insights")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardAiInsightsRespVO> getAiInsights() {
        return success(projectDashboardService.getAiInsights());
    }

    @GetMapping("/rework-stats")
    @Operation(summary = "Get project rework statistics")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardReworkRespVO> getReworkStats() {
        return success(projectDashboardService.getReworkStats());
    }

    @GetMapping("/capacity-stats")
    @Operation(summary = "Get process capacity statistics")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardCapacityRespVO> getCapacityStats() {
        return success(projectDashboardService.getCapacityStats());
    }

    @GetMapping("/customer-trend")
    @Operation(summary = "Get approved receipt trend by customer")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardCustomerTrendRespVO> getCustomerTrend() {
        return success(projectDashboardService.getCustomerTrend());
    }

    @GetMapping("/monthly-cutoff")
    @Operation(summary = "Get monthly cutoff report")
    @PreAuthorize("@ss.hasPermission('project:dashboard:query')")
    public CommonResult<ProjectDashboardMonthlyCutoffRespVO> getMonthlyCutoff(
            @RequestParam(value = "asOfDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate) {
        return success(projectDashboardService.getMonthlyCutoff(asOfDate));
    }

}
