package cn.iocoder.yudao.module.project.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseStatusTransitionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiAnalysisService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project base")
@RestController
@RequestMapping("/project/base")
@Validated
public class ProjectBaseController {

    @Resource
    private ProjectBaseService projectBaseService;
    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;
    @Resource
    private ProjectBaseResponseAssembler projectBaseResponseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create project base archive")
    @PreAuthorize("@ss.hasPermission('project:base:create')")
    public CommonResult<Long> createProject(@Validated(ProjectBaseSaveReqVO.Create.class) @RequestBody ProjectBaseSaveReqVO createReqVO) {
        return success(projectBaseService.createProject(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project base archive")
    @PreAuthorize("@ss.hasPermission('project:base:update')")
    public CommonResult<Boolean> updateProject(@Valid @RequestBody ProjectBaseSaveReqVO updateReqVO) {
        projectBaseService.updateProject(updateReqVO);
        return success(true);
    }

    @PostMapping("/transition")
    @Operation(summary = "Transition project main status")
    @PreAuthorize("@ss.hasPermission('project:base:update')")
    public CommonResult<Boolean> transitionProject(@Valid @RequestBody ProjectBaseStatusTransitionReqVO reqVO) {
        projectBaseService.transitionProject(getLoginUserId(), getLoginUserDeptId(), reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project base archive")
    @Parameter(name = "id", description = "Project ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:base:delete')")
    public CommonResult<Boolean> deleteProject(@RequestParam("id") Long id) {
        projectBaseService.deleteProject(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project base archive detail")
    @Parameter(name = "id", description = "Project ID", required = true, example = "1024")
    public CommonResult<ProjectBaseRespVO> getProject(@RequestParam("id") Long id) {
        ProjectBaseDO project = projectBaseService.validateProject(id);
        ProjectBaseRespVO respVO = BeanUtils.toBean(project, ProjectBaseRespVO.class);
        ProjectAiResultRespVO aiResult = projectAiAnalysisService.getLatestResult(ProjectBizTypeConstants.PROJECT, id);
        respVO.setAiResult(aiResult);
        projectBaseResponseAssembler.fill(Collections.singletonList(respVO));
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "Get project base archive page")
    public CommonResult<PageResult<ProjectBaseRespVO>> getProjectPage(@Valid ProjectBasePageReqVO pageReqVO) {
        PageResult<ProjectBaseDO> pageResult = projectBaseService.getProjectPage(pageReqVO);
        PageResult<ProjectBaseRespVO> response = BeanUtils.toBean(pageResult, ProjectBaseRespVO.class);
        projectBaseResponseAssembler.fill(response.getList());
        return success(response);
    }

}
