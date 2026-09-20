package cn.iocoder.yudao.module.project.service.ai.dashboard;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRunRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiSnapshotApplicationService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RESULT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_TASK_NOT_EXISTS;

@Service
@Validated
@RequiredArgsConstructor
public class ProjectAiDashboardServiceImpl implements ProjectAiDashboardService {

    private static final String STATUS_SUCCESS = "success";
    private static final String STATUS_PARTIAL = "partial";

    private final ProjectAiSnapshotApplicationService snapshotApplicationService;
    private final ProjectAiAnalysisTaskMapper taskMapper;
    private final ProjectAiAnalysisResultMapper resultMapper;
    private final PermissionCommonApi permissionApi;
    private final ProjectAiDashboardAssembler assembler;

    @Override
    @DataPermission(enable = false)
    public ProjectAiDashboardRespVO getLatest() {
        String scopeKey = currentScope().getScopeKey();
        List<ProjectAiAnalysisTaskDO> tasks = taskMapper.selectList(
                new LambdaQueryWrapper<ProjectAiAnalysisTaskDO>()
                        .eq(ProjectAiAnalysisTaskDO::getBizType, ProjectBizTypeConstants.AI_ANALYSIS)
                        .eq(ProjectAiAnalysisTaskDO::getScopeKey, scopeKey)
                        .in(ProjectAiAnalysisTaskDO::getStatus, STATUS_SUCCESS, STATUS_PARTIAL)
                        .orderByDesc(ProjectAiAnalysisTaskDO::getSnapshotDate)
                        .orderByDesc(ProjectAiAnalysisTaskDO::getId)
                        .last("LIMIT 20"));
        for (ProjectAiAnalysisTaskDO task : tasks) {
            List<ProjectAiAnalysisResultDO> results = resultMapper.selectListByTaskId(task.getId());
            if (results != null && !results.isEmpty()) {
                return assembleDashboard(task, results.get(0));
            }
        }
        return null;
    }

    @Override
    public ProjectAiDashboardRunRespVO refresh() {
        ProjectAiAnalysisTaskDO task = snapshotApplicationService.refreshCurrentUser(LocalDate.now());
        return toRunResponse(task);
    }

    @Override
    @DataPermission(enable = false)
    public ProjectAiDashboardRunRespVO getRun(Long id) {
        return toRunResponse(requireCurrentScopeTask(id));
    }

    @Override
    @DataPermission(enable = false)
    public PageResult<ProjectAiDashboardSourceRespVO> getSourcePage(
            ProjectAiDashboardSourcePageReqVO pageReqVO) {
        ProjectAiAnalysisTaskDO task = requireCurrentScopeTask(pageReqVO.getRunId());
        ProjectAiAnalysisResultDO result = requireSnapshotResult(task.getId());
        List<ProjectAiDashboardSourceRespVO> sources = assembler.assembleSources(
                task.getId(), pageReqVO.getSectionKey(), pageReqVO.getFindingId(), result);
        long offset = ((long) pageReqVO.getPageNo() - 1L) * pageReqVO.getPageSize();
        int fromIndex = (int) Math.min(offset, sources.size());
        int toIndex = Math.min(fromIndex + pageReqVO.getPageSize(), sources.size());
        return new PageResult<>(new ArrayList<>(sources.subList(fromIndex, toIndex)), (long) sources.size());
    }

    private ProjectAiDashboardRunRespVO toRunResponse(ProjectAiAnalysisTaskDO task) {
        ProjectAiDashboardRunRespVO response = new ProjectAiDashboardRunRespVO()
                .setRunId(String.valueOf(task.getId()))
                .setStatus(task.getStatus())
                .setErrorMessage(task.getErrorMessage());
        if (isResultStatus(task.getStatus())) {
            response.setDashboard(assembleDashboard(task, requireSnapshotResult(task.getId())));
        }
        return response;
    }

    private ProjectAiDashboardRespVO assembleDashboard(ProjectAiAnalysisTaskDO task,
            ProjectAiAnalysisResultDO result) {
        return assembler.assemble(task, result);
    }

    private ProjectAiAnalysisTaskDO requireCurrentScopeTask(Long id) {
        ProjectAiAnalysisTaskDO task = taskMapper.selectById(id);
        String scopeKey = currentScope().getScopeKey();
        if (task == null || !ProjectBizTypeConstants.AI_ANALYSIS.equals(task.getBizType())
                || !scopeKey.equals(task.getScopeKey())) {
            throw exception(AI_TASK_NOT_EXISTS);
        }
        return task;
    }

    private ProjectAiAnalysisResultDO requireSnapshotResult(Long taskId) {
        List<ProjectAiAnalysisResultDO> results = resultMapper.selectListByTaskId(taskId);
        if (results == null || results.isEmpty()) {
            throw exception(AI_RESULT_NOT_EXISTS);
        }
        return results.get(0);
    }

    private ProjectAiSnapshotApplicationService.SnapshotScope currentScope() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            throw new IllegalStateException("AI dashboard requires an authenticated user");
        }
        DeptDataPermissionRespDTO permission = permissionApi.getDeptDataPermission(userId);
        return snapshotApplicationService.buildSnapshotScope(
                TenantContextHolder.getRequiredTenantId(), userId, permission);
    }

    private boolean isResultStatus(String status) {
        return STATUS_SUCCESS.equals(status) || STATUS_PARTIAL.equals(status);
    }

}
