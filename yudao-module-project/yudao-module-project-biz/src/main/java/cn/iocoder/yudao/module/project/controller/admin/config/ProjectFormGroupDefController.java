package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFormGroupDefService;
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

@Tag(name = "Admin - Project form group definition")
@RestController
@RequestMapping("/project/form-group-def")
@Validated
public class ProjectFormGroupDefController {

    @Resource
    private ProjectFormGroupDefService projectFormGroupDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project form group definition")
    @PreAuthorize("@ss.hasPermission('project:form-group-def:create')")
    public CommonResult<Long> createFormGroupDef(@Valid @RequestBody ProjectFormGroupDefSaveReqVO createReqVO) {
        return success(projectFormGroupDefService.createFormGroupDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project form group definition")
    @PreAuthorize("@ss.hasPermission('project:form-group-def:update')")
    public CommonResult<Boolean> updateFormGroupDef(@Valid @RequestBody ProjectFormGroupDefSaveReqVO updateReqVO) {
        projectFormGroupDefService.updateFormGroupDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project form group definition")
    @Parameter(name = "id", description = "Form group definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:form-group-def:delete')")
    public CommonResult<Boolean> deleteFormGroupDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectFormGroupDefService.deleteFormGroupDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project form group definition")
    @Parameter(name = "id", description = "Form group definition ID", required = true, example = "1024")
    public CommonResult<ProjectFormGroupDefRespVO> getFormGroupDef(@RequestParam("id") Long id) {
        ProjectFormGroupDefDO formGroupDef = projectFormGroupDefService.getFormGroupDef(id);
        return success(BeanUtils.toBean(formGroupDef, ProjectFormGroupDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project form group definition page")
    public CommonResult<PageResult<ProjectFormGroupDefRespVO>> getFormGroupDefPage(
            @Valid ProjectFormGroupDefPageReqVO pageReqVO) {
        PageResult<ProjectFormGroupDefDO> pageResult =
                projectFormGroupDefService.getFormGroupDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectFormGroupDefRespVO.class));
    }

}
