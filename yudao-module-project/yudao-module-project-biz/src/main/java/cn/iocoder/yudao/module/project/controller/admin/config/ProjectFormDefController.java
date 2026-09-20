package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFormDefService;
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

@Tag(name = "Admin - Project form definition")
@RestController
@RequestMapping("/project/form-def")
@Validated
public class ProjectFormDefController {

    @Resource
    private ProjectFormDefService projectFormDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project form definition")
    @PreAuthorize("@ss.hasPermission('project:form-def:create')")
    public CommonResult<Long> createFormDef(@Valid @RequestBody ProjectFormDefSaveReqVO createReqVO) {
        return success(projectFormDefService.createFormDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project form definition")
    @PreAuthorize("@ss.hasPermission('project:form-def:update')")
    public CommonResult<Boolean> updateFormDef(@Valid @RequestBody ProjectFormDefSaveReqVO updateReqVO) {
        projectFormDefService.updateFormDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project form definition")
    @Parameter(name = "id", description = "Form definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:form-def:delete')")
    public CommonResult<Boolean> deleteFormDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectFormDefService.deleteFormDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project form definition")
    @Parameter(name = "id", description = "Form definition ID", required = true, example = "1024")
    public CommonResult<ProjectFormDefRespVO> getFormDef(@RequestParam("id") Long id) {
        ProjectFormDefDO formDef = projectFormDefService.getFormDef(id);
        return success(BeanUtils.toBean(formDef, ProjectFormDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project form definition page")
    public CommonResult<PageResult<ProjectFormDefRespVO>> getFormDefPage(@Valid ProjectFormDefPageReqVO pageReqVO) {
        PageResult<ProjectFormDefDO> pageResult = projectFormDefService.getFormDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectFormDefRespVO.class));
    }

}
