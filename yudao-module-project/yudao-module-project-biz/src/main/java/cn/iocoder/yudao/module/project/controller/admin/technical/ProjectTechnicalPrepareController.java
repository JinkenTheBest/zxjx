package cn.iocoder.yudao.module.project.controller.admin.technical;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPreparePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareRespVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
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
import java.util.List;
import javax.validation.constraints.Size;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project technical preparation")
@RestController
@RequestMapping("/project/technical-prepare")
@Validated
public class ProjectTechnicalPrepareController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Resource
    private ProjectTechnicalPrepareResponseAssembler projectTechnicalPrepareResponseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create project technical preparation")
    @PreAuthorize("@ss.hasPermission('project:technical-prepare:create')")
    public CommonResult<Long> createTechnicalPrepare(@Valid @RequestBody ProjectTechnicalPrepareSaveReqVO createReqVO) {
        return success(projectTechnicalPrepareService.createTechnicalPrepare(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project technical preparation")
    @PreAuthorize("@ss.hasPermission('project:technical-prepare:update')")
    public CommonResult<Boolean> updateTechnicalPrepare(@Valid @RequestBody ProjectTechnicalPrepareSaveReqVO updateReqVO) {
        projectTechnicalPrepareService.updateTechnicalPrepare(updateReqVO);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm project technical preparation")
    @Parameter(name = "id", description = "Technical preparation ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:technical-prepare:confirm')")
    public CommonResult<Boolean> confirmTechnicalPrepare(@RequestParam("id") Long id,
            @RequestParam(value = "reason", required = false) String reason) {
        projectTechnicalPrepareService.confirmTechnicalPrepare(getLoginUserId(), id, reason);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "Return project technical preparation")
    @Parameter(name = "id", description = "Technical preparation ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:technical-prepare:return')")
    public CommonResult<Boolean> returnTechnicalPrepare(@RequestParam("id") Long id,
            @RequestParam(value = "reason", required = true) String reason) {
        projectTechnicalPrepareService.returnTechnicalPrepare(getLoginUserId(), id, reason);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "Void project technical preparation")
    @Parameter(name = "id", description = "Technical preparation ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:technical-prepare:void')")
    public CommonResult<Boolean> voidTechnicalPrepare(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectTechnicalPrepareService.voidTechnicalPrepare(getLoginUserId(), id, reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project technical preparation detail")
    @Parameter(name = "id", description = "Technical preparation ID", required = true, example = "1024")
    public CommonResult<ProjectTechnicalPrepareRespVO> getTechnicalPrepare(@RequestParam("id") Long id) {
        ProjectTechnicalPrepareDO technicalPrepare = projectTechnicalPrepareService.validateTechnicalPrepare(id);
        ProjectTechnicalPrepareRespVO response = BeanUtils.toBean(technicalPrepare, ProjectTechnicalPrepareRespVO.class);
        projectTechnicalPrepareResponseAssembler.fill(Collections.singletonList(response));
        return success(projectNameAssembler.fill(response));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project technical preparation page")
    public CommonResult<PageResult<ProjectTechnicalPrepareRespVO>> getTechnicalPreparePage(
            @Valid ProjectTechnicalPreparePageReqVO pageReqVO) {
        PageResult<ProjectTechnicalPrepareDO> pageResult =
                projectTechnicalPrepareService.getTechnicalPreparePage(pageReqVO);
        PageResult<ProjectTechnicalPrepareRespVO> response = BeanUtils.toBean(pageResult, ProjectTechnicalPrepareRespVO.class);
        projectTechnicalPrepareResponseAssembler.fill(response.getList());
        return success(projectNameAssembler.fill(response));
    }

    @GetMapping("/latest-by-project")
    @Operation(summary = "查询当前可见项目的最新技术资料")
    public CommonResult<ProjectTechnicalPrepareRespVO> getLatestByProject(@RequestParam("projectId") Long projectId) {
        ProjectTechnicalPrepareDO prepare = projectTechnicalPrepareService.getLatestByProject(projectId);
        if (prepare == null) return success(null);
        ProjectTechnicalPrepareRespVO response = BeanUtils.toBean(prepare, ProjectTechnicalPrepareRespVO.class);
        projectTechnicalPrepareResponseAssembler.fill(Collections.singletonList(response));
        return success(response);
    }

    @GetMapping("/uploaded-project-ids")
    @Operation(summary = "查询已上传技术准备的项目")
    @PreAuthorize("@ss.hasPermission('project:technical-prepare:create')")
    public CommonResult<List<Long>> getUploadedProjectIds(
            @RequestParam("projectIds") @Size(min = 1, max = 100) List<Long> projectIds) {
        return success(projectTechnicalPrepareService.getUploadedProjectIds(projectIds));
    }

}
