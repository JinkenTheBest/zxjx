package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardExpenseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardAiInsightsRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCostStructureRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMaterialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardOverdueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProfitRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProgressRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectRankRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardProjectStatusRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReworkRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardSummaryRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWarningListRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardWorkHoursRespVO;

import java.time.LocalDate;
import java.util.function.BiPredicate;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;

public interface ProjectDashboardService {

    ProjectDashboardSummaryRespVO getSummary(Long userId);

    ProjectDashboardProgressRespVO getProjectProgress();

    ProjectDashboardProjectStatusRespVO getProjectStatus();

    ProjectDashboardProjectRankRespVO getProjectRank();

    ProjectDashboardProfitRankRespVO getProfitRank();

    ProjectDashboardCostStructureRespVO getCostStructure();

    ProjectDashboardCostStructureRespVO getCostStructure(LocalDate start, LocalDate endExclusive);

    ProjectDashboardCostStructureRespVO getCostStructure(LocalDate start, LocalDate endExclusive, Long projectId);

    ProjectDashboardWarningListRespVO getWarningList();

    ProjectDashboardWorkHoursRespVO getWorkHours();

    ProjectDashboardMaterialRespVO getMaterial();

    ProjectDashboardMaterialRespVO getMaterial(LocalDate start, LocalDate endExclusive);

    ProjectDashboardMaterialRespVO getMaterial(LocalDate start, LocalDate endExclusive,
                                                BiPredicate<ProjectBaseDO, ProjectMaterialDO> filter);

    ProjectDashboardExpenseRespVO getExpense();

    ProjectDashboardExpenseRespVO getExpense(LocalDate start, LocalDate endExclusive);

    ProjectDashboardExpenseRespVO getExpense(LocalDate start, LocalDate endExclusive, Long projectId);

    ProjectDashboardOverdueRespVO getOverdueProjects();

    ProjectDashboardAiInsightsRespVO getAiInsights();

    ProjectDashboardReworkRespVO getReworkStats();

    ProjectDashboardCapacityRespVO getCapacityStats();

    ProjectDashboardMonthlyCutoffRespVO getMonthlyCutoff(LocalDate asOfDate);

}
