package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundDetailQueryService;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project product inbound")
@RestController
@RequestMapping("/project/product-inbound")
@Validated
public class ProjectProductInboundController {

    @Resource
    private ProjectWarehouseResponseAssembler warehouseResponseAssembler;

    @Resource
    private ProjectProductInboundService projectProductInboundService;

    @Resource
    private ProjectProductInboundDetailQueryService detailQueryService;

    @PostMapping("/create")
    @Operation(summary = "Create product inbound draft")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:create')")
    public CommonResult<Long> createProductInbound(@Valid @RequestBody ProjectProductInboundSaveReqVO createReqVO) {
        return success(projectProductInboundService.createProductInbound(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update product inbound draft")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<Boolean> updateProductInbound(@Valid @RequestBody ProjectProductInboundSaveReqVO updateReqVO) {
        projectProductInboundService.updateProductInbound(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete product inbound draft")
    @Parameter(name = "id", description = "Product inbound ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:delete')")
    public CommonResult<Boolean> deleteProductInbound(@RequestParam("id") Long id) {
        projectProductInboundService.deleteProductInbound(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm product inbound and increase stock")
    @Parameter(name = "id", description = "Product inbound ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<Boolean> confirmProductInbound(@RequestParam("id") Long id) {
        projectProductInboundService.confirmProductInbound(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/reverse")
    @Operation(summary = "Reverse confirmed product inbound")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<Boolean> reverseProductInbound(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,
                "入库数量冲销失败：请通过入库数量冲销申请提交审批");
    }

    @GetMapping("/get")
    @Operation(summary = "Get product inbound detail")
    @Parameter(name = "id", description = "Product inbound ID", required = true, example = "1024")
    public CommonResult<ProjectProductInboundRespVO> getProductInbound(@RequestParam("id") Long id) {
        return success(detailQueryService.get(id));
    }

    @GetMapping("/page")
    @Operation(summary = "Get product inbound page")
    public CommonResult<PageResult<ProjectProductInboundRespVO>> getProductInboundPage(
            @Valid ProjectProductInboundPageReqVO pageReqVO) {
        PageResult<ProjectProductInboundDO> pageResult =
                projectProductInboundService.getProductInboundPage(pageReqVO);
        return success(warehouseResponseAssembler.fillInbound(BeanUtils.toBean(pageResult, ProjectProductInboundRespVO.class)));
    }

}
