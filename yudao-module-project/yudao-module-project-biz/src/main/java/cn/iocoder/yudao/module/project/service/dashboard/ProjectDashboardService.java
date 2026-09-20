package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardAiInsightsRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCustomerTrendRespVO;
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

import java.time.LocalDate;

public interface ProjectDashboardService {

    ProjectDashboardSummaryRespVO getSummary(Long userId);

    ProjectDashboardProgressRespVO getProjectProgress();

    ProjectDashboardProjectStatusRespVO getProjectStatus();

    ProjectDashboardProjectRankRespVO getProjectRank();

    ProjectDashboardProfitRankRespVO getProfitRank();

    ProjectDashboardCostStructureRespVO getCostStructure();

    ProjectDashboardReceiptTrendRespVO getReceiptTrend();

    ProjectDashboardWarningListRespVO getWarningList();

    ProjectDashboardWorkHoursRespVO getWorkHours();

    ProjectDashboardMaterialRespVO getMaterial();

    ProjectDashboardExpenseRespVO getExpense();

    ProjectDashboardOverdueRespVO getOverdueProjects();

    ProjectDashboardAiInsightsRespVO getAiInsights();

    ProjectDashboardReworkRespVO getReworkStats();

    ProjectDashboardCapacityRespVO getCapacityStats();

    ProjectDashboardCustomerTrendRespVO getCustomerTrend();

    ProjectDashboardMonthlyCutoffRespVO getMonthlyCutoff(LocalDate asOfDate);

}
