package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.service.material.ProjectProductOutboundService;
import cn.iocoder.yudao.module.project.service.material.ProjectWarehouseResponseAssembler;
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
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project product outbound")
@RestController
@RequestMapping("/project/product-outbound")
@Validated
public class ProjectProductOutboundController {

    @Resource
    private ProjectWarehouseResponseAssembler warehouseResponseAssembler;

    @Resource
    private ProjectProductOutboundService projectProductOutboundService;

    @PostMapping("/create")
    @Operation(summary = "Create product outbound draft")
    @PreAuthorize("@ss.hasPermission('project:product-outbound:create')")
    public CommonResult<Long> createProductOutbound(@Valid @RequestBody ProjectProductOutboundSaveReqVO createReqVO) {
        return success(projectProductOutboundService.createProductOutbound(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update product outbound draft")
    @PreAuthorize("@ss.hasPermission('project:product-outbound:update')")
    public CommonResult<Boolean> updateProductOutbound(
            @Valid @RequestBody ProjectProductOutboundSaveReqVO updateReqVO) {
        projectProductOutboundService.updateProductOutbound(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete product outbound draft")
    @Parameter(name = "id", description = "Product outbound ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:product-outbound:delete')")
    public CommonResult<Boolean> deleteProductOutbound(@RequestParam("id") Long id) {
        projectProductOutboundService.deleteProductOutbound(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm product outbound and deduct stock")
    @Parameter(name = "id", description = "Product outbound ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:product-outbound:update')")
    public CommonResult<Boolean> confirmProductOutbound(@RequestParam("id") Long id) {
        projectProductOutboundService.confirmProductOutbound(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/reverse")
    @Operation(summary = "Reverse confirmed product outbound")
    @PreAuthorize("@ss.hasPermission('project:product-outbound:update')")
    public CommonResult<Boolean> reverseProductOutbound(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectProductOutboundService.reverseProductOutbound(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get product outbound detail")
    @Parameter(name = "id", description = "Product outbound ID", required = true, example = "1024")
    public CommonResult<ProjectProductOutboundRespVO> getProductOutbound(@RequestParam("id") Long id) {
        ProjectProductOutboundDO outbound = projectProductOutboundService.validateProductOutbound(id);
        List<ProjectProductOutboundItemDO> items = projectProductOutboundService.getProductOutboundItemList(id);
        ProjectProductOutboundRespVO respVO = BeanUtils.toBean(outbound, ProjectProductOutboundRespVO.class);
        respVO.setItems(BeanUtils.toBean(items, ProjectProductOutboundRespVO.Item.class));
        return success(warehouseResponseAssembler.fillOutbound(respVO));
    }

    @GetMapping("/page")
    @Operation(summary = "Get product outbound page")
    public CommonResult<PageResult<ProjectProductOutboundRespVO>> getProductOutboundPage(
            @Valid ProjectProductOutboundPageReqVO pageReqVO) {
        PageResult<ProjectProductOutboundDO> pageResult =
                projectProductOutboundService.getProductOutboundPage(pageReqVO);
        return success(warehouseResponseAssembler.fillOutbound(BeanUtils.toBean(pageResult, ProjectProductOutboundRespVO.class)));
    }

}
