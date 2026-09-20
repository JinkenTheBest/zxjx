package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRunRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourceRespVO;
import cn.iocoder.yudao.module.project.service.ai.dashboard.ProjectAiDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.Positive;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "Admin - Project AI dashboard")
@RestController
@RequestMapping("/project/ai/dashboard")
@Validated
public class ProjectAiDashboardController {

    @Resource
    private ProjectAiDashboardService dashboardService;

    @GetMapping("/latest")
    @Operation(summary = "Get the latest AI dashboard snapshot in the current data scope")
    public CommonResult<ProjectAiDashboardRespVO> getLatest() {
        return success(dashboardService.getLatest());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Request an AI dashboard refresh in the current data scope")
    @PreAuthorize("@ss.hasPermission('project:ai:analyze')")
    public CommonResult<ProjectAiDashboardRunRespVO> refresh() {
        return success(dashboardService.refresh());
    }

    @GetMapping("/run/get")
    @Operation(summary = "Get an AI dashboard run in the current data scope")
    @Parameter(name = "id", description = "Snapshot run ID", required = true)
    public CommonResult<ProjectAiDashboardRunRespVO> getRun(
            @RequestParam("id") @Positive(message = "运行编号必须为正数") Long id) {
        return success(dashboardService.getRun(id));
    }

    @GetMapping("/source/page")
    @Operation(summary = "Get source evidence for an AI dashboard section")
    public CommonResult<PageResult<ProjectAiDashboardSourceRespVO>> getSourcePage(
            @Valid ProjectAiDashboardSourcePageReqVO pageReqVO) {
        return success(dashboardService.getSourcePage(pageReqVO));
    }

}
