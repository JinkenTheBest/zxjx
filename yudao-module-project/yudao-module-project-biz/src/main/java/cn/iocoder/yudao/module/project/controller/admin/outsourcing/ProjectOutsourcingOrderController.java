package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingProjectProductRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingProjectProductService;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingResponseAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import io.swagger.v3.oas.annotations.Operation;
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
import javax.validation.constraints.Positive;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project outsourcing order")
@RestController
@RequestMapping("/project/outsourcing/order")
@Validated
public class ProjectOutsourcingOrderController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectOutsourcingOrderService orderService;

    @Resource
    private ProjectOutsourcingResponseAssembler responseAssembler;

    @Resource
    private ProjectOutsourcingProjectProductService projectProductService;

    @GetMapping("/project-product")
    @Operation(summary = "读取有权项目的外协产品")
    @PreAuthorize("@ss.hasAnyPermissions('project:outsourcing-order:create', 'project:outsourcing-order:update', 'project:outsourcing-order:query')")
    public CommonResult<ProjectOutsourcingProjectProductRespVO> getProjectProduct(
            @RequestParam("projectId") @Positive Long projectId) {
        ProjectBaseDO project = projectProductService.getProjectProduct(projectId);
        ProjectOutsourcingProjectProductRespVO response = new ProjectOutsourcingProjectProductRespVO();
        response.setProductName(project.getProductName());
        response.setProductQty(project.getProductQty() == null ? null : project.getProductQty().toPlainString());
        response.setProductUnit(project.getProductUnit());
        return success(response);
    }

    @PostMapping("/create")
    @Operation(summary = "Create outsourcing order")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-order:create')")
    public CommonResult<Long> createOrder(@Valid @RequestBody ProjectOutsourcingOrderSaveReqVO request) {
        return success(orderService.createOrder(toSaveDTO(request), getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "Update outsourcing order")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-order:update')")
    public CommonResult<Boolean> updateOrder(@Valid @RequestBody ProjectOutsourcingOrderSaveReqVO request) {
        orderService.updateOrder(toSaveDTO(request), getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete outsourcing order")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-order:delete')")
    public CommonResult<Boolean> deleteOrder(@RequestParam("id") @Positive Long id,
                                              @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        orderService.deleteOrder(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/release")
    @Operation(summary = "Release outsourcing order")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-order:release')")
    public CommonResult<Boolean> releaseOrder(@RequestParam("id") @Positive Long id,
                                               @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        orderService.releaseOrder(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/cancel")
    @Operation(summary = "Cancel outsourcing order")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-order:cancel')")
    public CommonResult<Boolean> cancelOrder(@RequestParam("id") @Positive Long id,
                                              @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        orderService.cancelOrder(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get outsourcing order")
    public CommonResult<ProjectOutsourcingOrderRespVO> getOrder(@RequestParam("id") @Positive Long id) {
        ProjectOutsourcingOrderDO order = orderService.getOrder(id);
        if (order == null) {
            return success(null);
        }
        ProjectOutsourcingOrderRespVO response =
                BeanUtils.toBean(order, ProjectOutsourcingOrderRespVO.class);
        response.setItems(BeanUtils.toBean(orderService.getOrderItems(id), ProjectOutsourcingOrderRespVO.Item.class));
        responseAssembler.fillOrders(Collections.singletonList(response));
        return success(projectNameAssembler.fill(response));
    }

    @GetMapping("/page")
    @Operation(summary = "Get outsourcing order page")
    public CommonResult<PageResult<ProjectOutsourcingOrderRespVO>> getOrderPage(
            @Valid ProjectOutsourcingOrderPageReqVO request) {
        ProjectOutsourcingOrderPageDTO pageRequest = BeanUtils.toBean(request, ProjectOutsourcingOrderPageDTO.class);
        PageResult<ProjectOutsourcingOrderDO> page = orderService.getOrderPage(pageRequest);
        PageResult<ProjectOutsourcingOrderRespVO> response = BeanUtils.toBean(page, ProjectOutsourcingOrderRespVO.class);
        responseAssembler.fillOrders(response.getList());
        return success(projectNameAssembler.fill(response));
    }

    private ProjectOutsourcingOrderSaveDTO toSaveDTO(ProjectOutsourcingOrderSaveReqVO request) {
        ProjectOutsourcingOrderSaveDTO result = BeanUtils.toBean(request, ProjectOutsourcingOrderSaveDTO.class);
        result.setItems(BeanUtils.toBean(request.getItems(), ProjectOutsourcingOrderItemDTO.class));
        return result;
    }

    private ProjectOutsourcingActionDTO toActionDTO(ProjectOutsourcingActionReqVO request) {
        return BeanUtils.toBean(request, ProjectOutsourcingActionDTO.class);
    }

}
