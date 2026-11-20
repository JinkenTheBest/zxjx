package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialOptionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSafeStockReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialService;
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

@Tag(name = "Admin - Project material")
@RestController
@RequestMapping("/project/material")
@Validated
public class ProjectMaterialController {

    @Resource
    private ProjectMaterialService projectMaterialService;

    @GetMapping("/option-page")
    @Operation(summary = "获得当前租户启用物料的精简选择项")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<PageResult<ProjectMaterialOptionRespVO>> getMaterialOptionPage(
            @Valid PageParam pageParam,
            @RequestParam(value = "materialCode", required = false) String materialCode,
            @RequestParam(value = "materialName", required = false) String materialName) {
        // 选项不依赖物料管理权限；复用原查询的租户/逻辑删除过滤，只接收名称和编码检索。
        ProjectMaterialPageReqVO query = new ProjectMaterialPageReqVO();
        query.setPageNo(pageParam.getPageNo());
        query.setPageSize(pageParam.getPageSize());
        query.setMaterialCode(materialCode);
        query.setMaterialName(materialName);
        query.setStatus(CommonStatusEnum.ENABLE.getStatus());
        PageResult<ProjectMaterialDO> pageResult = projectMaterialService.getMaterialPage(query);
        return success(BeanUtils.toBean(pageResult, ProjectMaterialOptionRespVO.class));
    }

    @GetMapping("/option-get")
    @Operation(summary = "获得已有物料选择项的名称，用于编辑回显")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<ProjectMaterialOptionRespVO> getMaterialOption(@RequestParam("id") Long id) {
        ProjectMaterialDO material = projectMaterialService.validateMaterial(id);
        return success(BeanUtils.toBean(material, ProjectMaterialOptionRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "Create project material")
    @PreAuthorize("@ss.hasPermission('project:material:create')")
    public CommonResult<Long> createMaterial(@Valid @RequestBody ProjectMaterialSaveReqVO createReqVO) {
        return success(projectMaterialService.createMaterial(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project material")
    @PreAuthorize("@ss.hasPermission('project:material:update')")
    public CommonResult<Boolean> updateMaterial(@Valid @RequestBody ProjectMaterialSaveReqVO updateReqVO) {
        projectMaterialService.updateMaterial(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-safe-stock")
    @Operation(summary = "设置物料安全库存")
    @PreAuthorize("@ss.hasPermission('project:material:update')")
    public CommonResult<Boolean> updateSafeStock(@Valid @RequestBody ProjectMaterialSafeStockReqVO reqVO) {
        projectMaterialService.updateSafeStock(reqVO.getId(), reqVO.getSafeStock());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project material")
    @Parameter(name = "id", description = "Material ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:material:delete')")
    public CommonResult<Boolean> deleteMaterial(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectMaterialService.deleteMaterial(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project material detail")
    @Parameter(name = "id", description = "Material ID", required = true, example = "1024")
    public CommonResult<ProjectMaterialRespVO> getMaterial(@RequestParam("id") Long id) {
        ProjectMaterialDO material = projectMaterialService.validateMaterial(id);
        return success(BeanUtils.toBean(material, ProjectMaterialRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project material page")
    public CommonResult<PageResult<ProjectMaterialRespVO>> getMaterialPage(
            @Valid ProjectMaterialPageReqVO pageReqVO) {
        PageResult<ProjectMaterialDO> pageResult = projectMaterialService.getMaterialPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectMaterialRespVO.class));
    }

}
