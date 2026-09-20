package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileAcceptanceCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileAcceptanceInboundCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundService;
import cn.iocoder.yudao.module.project.service.material.ProjectWarehouseResponseAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceCapacityQueryService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceService;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceInboundCapacityDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Mobile - Project acceptance and product inbound")
@RestController
@RequestMapping("/project/mobile")
@Validated
public class ProjectMobileAcceptanceController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectAcceptanceService acceptanceService;
    @Resource
    private ProjectAcceptanceCapacityQueryService capacityQueryService;
    @Resource
    private ProjectProductInboundService productInboundService;

    @Resource
    private ProjectQualityResponseAssembler qualityResponseAssembler;
    @Resource
    private ProjectWarehouseResponseAssembler warehouseResponseAssembler;

    @GetMapping("/acceptance-record/capacity")
    @Operation(summary = "Get order acceptance capacity")
    public CommonResult<ProjectMobileAcceptanceCapacityRespVO> getAcceptanceCapacity(
            @RequestParam("projectId") Long projectId) {
        ProjectAcceptanceCapacityDTO capacity = capacityQueryService.getAcceptanceCapacity(projectId);
        return success(projectNameAssembler.fill(BeanUtils.toBean(capacity, ProjectMobileAcceptanceCapacityRespVO.class)));
    }

    @GetMapping("/acceptance-record/inbound-capacity")
    @Operation(summary = "Get acceptance-backed inbound capacity list")
    public CommonResult<List<ProjectMobileAcceptanceInboundCapacityRespVO>> getAcceptanceInboundCapacity(
            @RequestParam("projectId") Long projectId) {
        List<ProjectAcceptanceInboundCapacityDTO> capacities = capacityQueryService.getInboundCapacityList(projectId);
        List<ProjectMobileAcceptanceInboundCapacityRespVO> response =
                BeanUtils.toBean(capacities, ProjectMobileAcceptanceInboundCapacityRespVO.class);
        response.forEach(item -> item.setProjectId(projectId));
        return success(projectNameAssembler.fill(response));
    }

    @GetMapping("/acceptance-record/get")
    @Operation(summary = "Get acceptance batch detail")
    @Parameter(name = "id", description = "Acceptance record ID", required = true, example = "1024")
    public CommonResult<ProjectAcceptanceRespVO> getAcceptanceRecord(@RequestParam("id") Long id) {
        ProjectAcceptanceRecordDO record = acceptanceService.validateAcceptanceRecord(id);
        return success(projectNameAssembler.fill(qualityResponseAssembler.fillAcceptance(
                BeanUtils.toBean(record, ProjectAcceptanceRespVO.class))));
    }

    @GetMapping("/acceptance-record/page")
    @Operation(summary = "Get acceptance batch page")
    public CommonResult<PageResult<ProjectAcceptanceRespVO>> getAcceptanceRecordPage(
            @Valid ProjectAcceptancePageReqVO pageReqVO) {
        PageResult<ProjectAcceptanceRecordDO> page = acceptanceService.getAcceptanceRecordPage(pageReqVO);
        return success(projectNameAssembler.fill(qualityResponseAssembler.fillAcceptance(
                BeanUtils.toBean(page, ProjectAcceptanceRespVO.class))));
    }

    @PostMapping("/product-inbound/create")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:create')")
    @Operation(summary = "Create an acceptance-backed product inbound draft")
    public CommonResult<Long> createProductInbound(@Valid @RequestBody ProjectProductInboundSaveReqVO reqVO) {
        return success(productInboundService.createProductInbound(reqVO));
    }

    @GetMapping("/product-inbound/get")
    @Operation(summary = "Get product inbound detail with acceptance source IDs")
    @Parameter(name = "id", description = "Product inbound ID", required = true, example = "1024")
    public CommonResult<ProjectProductInboundRespVO> getProductInbound(@RequestParam("id") Long id) {
        ProjectProductInboundDO inbound = productInboundService.validateProductInbound(id);
        List<ProjectProductInboundItemDO> items = productInboundService.getProductInboundItemList(id);
        ProjectProductInboundRespVO response = BeanUtils.toBean(inbound, ProjectProductInboundRespVO.class);
        response.setItems(BeanUtils.toBean(items, ProjectProductInboundRespVO.Item.class));
        return success(warehouseResponseAssembler.fillInbound(response));
    }

    @PostMapping("/product-inbound/confirm")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    @Operation(summary = "Confirm inbound after the domain service rechecks acceptance capacity")
    public CommonResult<Boolean> confirmProductInbound(@RequestParam("id") Long id) {
        productInboundService.confirmProductInbound(id, getLoginUserId());
        return success(true);
    }

}
