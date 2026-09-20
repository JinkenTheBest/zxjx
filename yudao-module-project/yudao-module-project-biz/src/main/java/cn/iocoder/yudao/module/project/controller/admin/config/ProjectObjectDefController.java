package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.service.config.ProjectObjectDefService;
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

@Tag(name = "Admin - Project business object definition")
@RestController
@RequestMapping("/project/object-def")
@Validated
public class ProjectObjectDefController {

    @Resource
    private ProjectObjectDefService projectObjectDefService;

    @PostMapping("/create")
    @Operation(summary = "Create project business object definition")
    @PreAuthorize("@ss.hasPermission('project:object-def:create')")
    public CommonResult<Long> createObjectDef(@Valid @RequestBody ProjectObjectDefSaveReqVO createReqVO) {
        return success(projectObjectDefService.createObjectDef(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project business object definition")
    @PreAuthorize("@ss.hasPermission('project:object-def:update')")
    public CommonResult<Boolean> updateObjectDef(@Valid @RequestBody ProjectObjectDefSaveReqVO updateReqVO) {
        projectObjectDefService.updateObjectDef(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project business object definition")
    @Parameter(name = "id", description = "Business object definition ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:object-def:delete')")
    public CommonResult<Boolean> deleteObjectDef(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectObjectDefService.deleteObjectDef(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project business object definition")
    @Parameter(name = "id", description = "Business object definition ID", required = true, example = "1024")
    public CommonResult<ProjectObjectDefRespVO> getObjectDef(@RequestParam("id") Long id) {
        ProjectObjectDefDO objectDef = projectObjectDefService.getObjectDef(id);
        return success(BeanUtils.toBean(objectDef, ProjectObjectDefRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project business object definition page")
    public CommonResult<PageResult<ProjectObjectDefRespVO>> getObjectDefPage(
            @Valid ProjectObjectDefPageReqVO pageReqVO) {
        PageResult<ProjectObjectDefDO> pageResult = projectObjectDefService.getObjectDefPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectObjectDefRespVO.class));
    }

}
