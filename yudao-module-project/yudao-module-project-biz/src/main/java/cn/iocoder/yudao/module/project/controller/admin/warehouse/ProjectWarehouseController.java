package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseLifecycleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.util.List;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 仓库档案")
@RestController
@RequestMapping("/project/warehouse")
@Validated
public class ProjectWarehouseController {
    private static final String NAVIGATION_PERMISSION = "@ss.hasAnyPermissions('project:warehouse:query', "
            + "'project:product-inbound:query', 'project:product-inbound:create', 'project:product-inbound:update', "
            + "'project:product-outbound:query', 'project:product-outbound:create', 'project:product-outbound:update', "
            + "'project:material:query', 'project:stock-ledger:query', 'project:stock-initialization:create')";

    @Resource
    private ProjectWarehouseService warehouseService;

    @Resource
    private ProjectWarehouseLifecycleService warehouseLifecycleService;

    @PutMapping("/update-status")
    @Operation(summary = "启用或停用仓库")
    @PreAuthorize("@ss.hasPermission('project:warehouse:update')")
    public CommonResult<Boolean> updateWarehouseStatus(@Valid @RequestBody ProjectWarehouseStatusReqVO reqVO) {
        warehouseLifecycleService.updateStatus(reqVO.getId(), reqVO.getStatus().intValue());
        return success(true);
    }

    @PostMapping("/create")
    @Operation(summary = "新增仓库")
    @PreAuthorize("@ss.hasPermission('project:warehouse:create')")
    public CommonResult<Long> createWarehouse(@Valid @RequestBody ProjectWarehouseSaveReqVO reqVO) {
        return success(warehouseService.createWarehouse(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "编辑仓库名称")
    @PreAuthorize("@ss.hasPermission('project:warehouse:update')")
    public CommonResult<Boolean> updateWarehouse(
            @Validated(ProjectWarehouseSaveReqVO.Update.class) @RequestBody ProjectWarehouseSaveReqVO reqVO) {
        warehouseService.updateWarehouse(reqVO);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得仓库基本资料")
    @PreAuthorize(NAVIGATION_PERMISSION)
    public CommonResult<ProjectWarehouseRespVO> getWarehouse(
            @RequestParam("id") @Positive(message = "仓库查询失败：仓库编号必须大于零") Long id) {
        return success(BeanUtils.toBean(warehouseService.getWarehouse(id), ProjectWarehouseRespVO.class));
    }

    @GetMapping("/navigation-list")
    @Operation(summary = "获得当前租户仓库只读导航目录")
    @PreAuthorize(NAVIGATION_PERMISSION)
    public CommonResult<List<ProjectWarehouseNavigationRespVO>> getWarehouseNavigationList() {
        return success(BeanUtils.toBean(warehouseService.getWarehouseNavigationList(), ProjectWarehouseNavigationRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得仓库分页")
    @PreAuthorize("@ss.hasPermission('project:warehouse:query')")
    public CommonResult<PageResult<ProjectWarehouseRespVO>> getWarehousePage(@Valid ProjectWarehousePageReqVO reqVO) {
        return success(BeanUtils.toBean(warehouseService.getWarehousePage(reqVO), ProjectWarehouseRespVO.class));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得可用仓库选项")
    @PreAuthorize("@ss.hasAnyPermissions('project:warehouse:query', 'project:warehouse:create', 'project:warehouse:update', "
            + "'project:product-inbound:create', 'project:product-inbound:update', "
            + "'project:material-requisition:create', 'project:material-requisition:update', "
            + "'project:product-outbound:create', 'project:product-outbound:update')")
    public CommonResult<List<ProjectWarehouseRespVO>> getWarehouseSimpleList() {
        return success(BeanUtils.toBean(warehouseService.getWarehouseSimpleList(), ProjectWarehouseRespVO.class));
    }
}
