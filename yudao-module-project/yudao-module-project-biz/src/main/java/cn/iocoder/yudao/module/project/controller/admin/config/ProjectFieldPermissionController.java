package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFieldPermissionService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project field permission")
@RestController
@RequestMapping("/project/field-permission")
@Validated
public class ProjectFieldPermissionController {

    @Resource
    private ProjectFieldPermissionService projectFieldPermissionService;

    @PostMapping("/create")
    @Operation(summary = "Create project field permission")
    @PreAuthorize("@ss.hasPermission('project:field-permission:create')")
    public CommonResult<Long> createFieldPermission(@Valid @RequestBody ProjectFieldPermissionSaveReqVO createReqVO) {
        return success(projectFieldPermissionService.createFieldPermission(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project field permission")
    @PreAuthorize("@ss.hasPermission('project:field-permission:update')")
    public CommonResult<Boolean> updateFieldPermission(@Valid @RequestBody ProjectFieldPermissionSaveReqVO updateReqVO) {
        projectFieldPermissionService.updateFieldPermission(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project field permission")
    @Parameter(name = "id", description = "Permission ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:field-permission:delete')")
    public CommonResult<Boolean> deleteFieldPermission(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectFieldPermissionService.deleteFieldPermission(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project field permission")
    @Parameter(name = "id", description = "Permission ID", required = true, example = "1024")
    public CommonResult<ProjectFieldPermissionRespVO> getFieldPermission(@RequestParam("id") Long id) {
        ProjectFieldPermissionDO fieldPermission = projectFieldPermissionService.getFieldPermission(id);
        return success(BeanUtils.toBean(fieldPermission, ProjectFieldPermissionRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project field permission page")
    public CommonResult<PageResult<ProjectFieldPermissionRespVO>> getFieldPermissionPage(
            @Valid ProjectFieldPermissionPageReqVO pageReqVO) {
        PageResult<ProjectFieldPermissionDO> pageResult =
                projectFieldPermissionService.getFieldPermissionPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectFieldPermissionRespVO.class));
    }

}
