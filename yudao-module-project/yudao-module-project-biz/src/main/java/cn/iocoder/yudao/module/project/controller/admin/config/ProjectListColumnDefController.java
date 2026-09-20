package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectListColumnDefService;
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

@Tag(name = "Admin - Project list column definition")
@RestController
@RequestMapping("/project/list-column-def")
@Validated
public class ProjectListColumnDefController {

    @Resource
    private ProjectListColumnDefService projectListColumnDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project list column definition")
    @PreAuthorize("@ss.hasPermission('project:list-column-def:create')")
    public CommonResult<Long> createListColumnDef(@Valid @RequestBody ProjectListColumnDefSaveReqVO createReqVO) {
        return success(projectListColumnDefService.createListColumnDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project list column definition")
    @PreAuthorize("@ss.hasPermission('project:list-column-def:update')")
    public CommonResult<Boolean> updateListColumnDef(@Valid @RequestBody ProjectListColumnDefSaveReqVO updateReqVO) {
        projectListColumnDefService.updateListColumnDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project list column definition")
    @Parameter(name = "id", description = "List column definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:list-column-def:delete')")
    public CommonResult<Boolean> deleteListColumnDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectListColumnDefService.deleteListColumnDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project list column definition")
    @Parameter(name = "id", description = "List column definition ID", required = true, example = "1024")
    public CommonResult<ProjectListColumnDefRespVO> getListColumnDef(@RequestParam("id") Long id) {
        ProjectListColumnDefDO listColumnDef = projectListColumnDefService.getListColumnDef(id);
        return success(BeanUtils.toBean(listColumnDef, ProjectListColumnDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project list column definition page")
    public CommonResult<PageResult<ProjectListColumnDefRespVO>> getListColumnDefPage(
            @Valid ProjectListColumnDefPageReqVO pageReqVO) {
        PageResult<ProjectListColumnDefDO> pageResult = projectListColumnDefService.getListColumnDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectListColumnDefRespVO.class));
    }

}
