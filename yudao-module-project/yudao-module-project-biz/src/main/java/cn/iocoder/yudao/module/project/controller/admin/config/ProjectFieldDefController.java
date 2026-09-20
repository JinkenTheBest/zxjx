package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectFieldDefService;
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

@Tag(name = "Admin - Project field definition")
@RestController
@RequestMapping("/project/field-def")
@Validated
public class ProjectFieldDefController {

    @Resource
    private ProjectFieldDefService projectFieldDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project field definition")
    @PreAuthorize("@ss.hasPermission('project:field-def:create')")
    public CommonResult<Long> createFieldDef(@Valid @RequestBody ProjectFieldDefSaveReqVO createReqVO) {
        return success(projectFieldDefService.createFieldDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project field definition")
    @PreAuthorize("@ss.hasPermission('project:field-def:update')")
    public CommonResult<Boolean> updateFieldDef(@Valid @RequestBody ProjectFieldDefSaveReqVO updateReqVO) {
        projectFieldDefService.updateFieldDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project field definition")
    @Parameter(name = "id", description = "Field definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:field-def:delete')")
    public CommonResult<Boolean> deleteFieldDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectFieldDefService.deleteFieldDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project field definition")
    @Parameter(name = "id", description = "Field definition ID", required = true, example = "1024")
    public CommonResult<ProjectFieldDefRespVO> getFieldDef(@RequestParam("id") Long id) {
        ProjectFieldDefDO fieldDef = projectFieldDefService.getFieldDef(id);
        return success(BeanUtils.toBean(fieldDef, ProjectFieldDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project field definition page")
    public CommonResult<PageResult<ProjectFieldDefRespVO>> getFieldDefPage(@Valid ProjectFieldDefPageReqVO pageReqVO) {
        PageResult<ProjectFieldDefDO> pageResult = projectFieldDefService.getFieldDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectFieldDefRespVO.class));
    }

}
