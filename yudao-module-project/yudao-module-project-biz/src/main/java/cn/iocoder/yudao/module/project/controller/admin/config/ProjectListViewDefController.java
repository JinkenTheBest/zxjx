package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectListViewDefService;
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

@Tag(name = "Admin - Project list view definition")
@RestController
@RequestMapping("/project/list-view-def")
@Validated
public class ProjectListViewDefController {

    @Resource
    private ProjectListViewDefService projectListViewDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project list view definition")
    @PreAuthorize("@ss.hasPermission('project:list-view-def:create')")
    public CommonResult<Long> createListViewDef(@Valid @RequestBody ProjectListViewDefSaveReqVO createReqVO) {
        return success(projectListViewDefService.createListViewDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project list view definition")
    @PreAuthorize("@ss.hasPermission('project:list-view-def:update')")
    public CommonResult<Boolean> updateListViewDef(@Valid @RequestBody ProjectListViewDefSaveReqVO updateReqVO) {
        projectListViewDefService.updateListViewDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project list view definition")
    @Parameter(name = "id", description = "List view definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:list-view-def:delete')")
    public CommonResult<Boolean> deleteListViewDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectListViewDefService.deleteListViewDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project list view definition")
    @Parameter(name = "id", description = "List view definition ID", required = true, example = "1024")
    public CommonResult<ProjectListViewDefRespVO> getListViewDef(@RequestParam("id") Long id) {
        ProjectListViewDefDO listViewDef = projectListViewDefService.getListViewDef(id);
        return success(BeanUtils.toBean(listViewDef, ProjectListViewDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project list view definition page")
    public CommonResult<PageResult<ProjectListViewDefRespVO>> getListViewDefPage(
            @Valid ProjectListViewDefPageReqVO pageReqVO) {
        PageResult<ProjectListViewDefDO> pageResult = projectListViewDefService.getListViewDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectListViewDefRespVO.class));
    }

}
