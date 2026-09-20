package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFormFieldDefService;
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

@Tag(name = "Admin - Project form field definition")
@RestController
@RequestMapping("/project/form-field-def")
@Validated
public class ProjectFormFieldDefController {

    @Resource
    private ProjectFormFieldDefService projectFormFieldDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project form field definition")
    @PreAuthorize("@ss.hasPermission('project:form-field-def:create')")
    public CommonResult<Long> createFormFieldDef(@Valid @RequestBody ProjectFormFieldDefSaveReqVO createReqVO) {
        return success(projectFormFieldDefService.createFormFieldDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project form field definition")
    @PreAuthorize("@ss.hasPermission('project:form-field-def:update')")
    public CommonResult<Boolean> updateFormFieldDef(@Valid @RequestBody ProjectFormFieldDefSaveReqVO updateReqVO) {
        projectFormFieldDefService.updateFormFieldDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project form field definition")
    @Parameter(name = "id", description = "Form field definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:form-field-def:delete')")
    public CommonResult<Boolean> deleteFormFieldDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectFormFieldDefService.deleteFormFieldDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project form field definition")
    @Parameter(name = "id", description = "Form field definition ID", required = true, example = "1024")
    public CommonResult<ProjectFormFieldDefRespVO> getFormFieldDef(@RequestParam("id") Long id) {
        ProjectFormFieldDefDO formFieldDef = projectFormFieldDefService.getFormFieldDef(id);
        return success(BeanUtils.toBean(formFieldDef, ProjectFormFieldDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project form field definition page")
    public CommonResult<PageResult<ProjectFormFieldDefRespVO>> getFormFieldDefPage(
            @Valid ProjectFormFieldDefPageReqVO pageReqVO) {
        PageResult<ProjectFormFieldDefDO> pageResult =
                projectFormFieldDefService.getFormFieldDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectFormFieldDefRespVO.class));
    }

}
