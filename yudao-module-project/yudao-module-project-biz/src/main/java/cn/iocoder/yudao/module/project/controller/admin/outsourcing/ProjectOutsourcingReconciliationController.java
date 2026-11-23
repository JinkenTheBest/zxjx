package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationPreviewRespVO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationPreviewService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationContextService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingRepairSettlementPlanner;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationUpdateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingResponseAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationContextDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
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
import javax.validation.constraints.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project outsourcing reconciliation")
@RestController
@RequestMapping("/project/outsourcing/reconciliation")
@Validated
public class ProjectOutsourcingReconciliationController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectOutsourcingReconciliationService reconciliationService;

    @Resource
    private ProjectOutsourcingResponseAssembler responseAssembler;

    @Resource
    private ProjectOutsourcingReconciliationPreviewService previewService;

    @Resource
    private ProjectOutsourcingReconciliationContextService contextService;

    @Resource(name = "ss")
    private SecurityFrameworkService securityService;

    @GetMapping("/order-options")
    @Operation(summary = "查询可创建外协对账的项目订单选项")
    @PreAuthorize("@ss.hasAnyPermissions('project:outsourcing-reconciliation:create', 'project:outsourcing-reconciliation:update')")
    public CommonResult<PageResult<ProjectOutsourcingReconciliationContextDTO.Order>> getOrderOptions(
            @RequestParam("projectId") @Positive Long projectId,
            @RequestParam(value = "orderNo", required = false) @Size(max = 64) String orderNo,
            @Valid PageParam page) {
        return success(contextService.getOrderOptions(projectId, orderNo, page));
    }

    @GetMapping("/order-context")
    @Operation(summary = "按现有查询权限读取外协对账所关联的订单与收货")
    @PreAuthorize("@ss.hasAnyPermissions('project:outsourcing-reconciliation:create', 'project:outsourcing-reconciliation:update')")
    public CommonResult<ProjectOutsourcingReconciliationContextDTO> getOrderContext(
            @RequestParam("orderId") @Positive Long orderId) {
        return success(contextService.getOrderContext(orderId,
                securityService.hasPermission("project:outsourcing-order:query"),
                securityService.hasPermission("project:outsourcing-receipt:query")));
    }

    @GetMapping("/preview")
    @Operation(summary = "预览已保存对账草稿费用，不入账")
    public CommonResult<ProjectOutsourcingReconciliationPreviewRespVO> previewReconciliation(
            @RequestParam("id") @Positive Long id) {
        // 与详情查询保持相同可见范围；预览服务先查询可见单据，再读取其关联事实。
        ProjectOutsourcingRepairSettlementPlanner.Plan plan = previewService.preview(id);
        ProjectOutsourcingReconciliationPreviewRespVO response = BeanUtils.toBean(
                plan.getSummary(), ProjectOutsourcingReconciliationPreviewRespVO.class);
        response.setReconciliationId(id);
        response.setFinalPayableAmount(plan.getFinalPayableAmount());
        response.setFinalTaxRate(plan.getFinalTaxRate());
        response.setFinalNetPayableAmount(plan.getFinalNetPayableAmount());
        response.setEffectivePayableAmount(plan.getSummary().getPayableAmount());
        response.setCharges(BeanUtils.toBean(plan.getCharges(), ProjectOutsourcingReconciliationRespVO.Charge.class));
        return success(response);
    }

    @PostMapping("/create")
    @Operation(summary = "Create outsourcing reconciliation")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-reconciliation:create')")
    public CommonResult<Long> createReconciliation(
            @Valid @RequestBody ProjectOutsourcingReconciliationCreateReqVO request) {
        return success(reconciliationService.createReconciliation(toCreateDTO(request), getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "Update outsourcing reconciliation")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-reconciliation:update')")
    public CommonResult<Boolean> updateReconciliation(
            @Valid @RequestBody ProjectOutsourcingReconciliationUpdateReqVO request) {
        reconciliationService.updateReconciliation(toUpdateDTO(request), getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete outsourcing reconciliation")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-reconciliation:delete')")
    public CommonResult<Boolean> deleteReconciliation(@RequestParam("id") @Positive Long id,
            @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        reconciliationService.deleteReconciliation(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm outsourcing reconciliation")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-reconciliation:confirm')")
    public CommonResult<Boolean> confirmReconciliation(@RequestParam("id") @Positive Long id,
            @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        reconciliationService.confirmReconciliation(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/reverse")
    @Operation(summary = "Reverse outsourcing reconciliation")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-reconciliation:reverse')")
    public CommonResult<Boolean> reverseReconciliation(@RequestParam("id") @Positive Long id,
            @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        reconciliationService.reverseReconciliation(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get outsourcing reconciliation")
    public CommonResult<ProjectOutsourcingReconciliationRespVO> getReconciliation(
            @RequestParam("id") @Positive Long id) {
        ProjectOutsourcingReconciliationDetailDTO detail = reconciliationService.getReconciliationDetail(id);
        if (detail == null) {
            return success(null);
        }
        ProjectOutsourcingReconciliationRespVO response =
                BeanUtils.toBean(detail.getReconciliation(), ProjectOutsourcingReconciliationRespVO.class);
        response.setOrderType(detail.getOrderType());
        response.setCharges(BeanUtils.toBean(detail.getCharges(),
                ProjectOutsourcingReconciliationRespVO.Charge.class));
        response.setLosses(BeanUtils.toBean(detail.getLosses(),
                ProjectOutsourcingReconciliationRespVO.Loss.class));
        response.setCancelSnapshots(BeanUtils.toBean(detail.getCancelSnapshots(),
                ProjectOutsourcingReconciliationRespVO.CancelSnapshot.class));
        if (detail.getReceiptSnapshots() != null
                && securityService.hasPermission("project:outsourcing-reconciliation:query")
                && securityService.hasPermission("project:outsourcing-receipt:query")) {
            response.setReceiptSnapshots(detail.getReceiptSnapshots());
        }
        response.setInputQuantityFacts(BeanUtils.toBean(detail.getInputQuantityFacts(),
                ProjectOutsourcingReconciliationRespVO.InputQuantityFact.class));
        response.setLossAllocations(toLossAllocations(detail));
        response.setStockLedgers(BeanUtils.toBean(detail.getStockLedgers(),
                ProjectOutsourcingReconciliationRespVO.StockLedger.class));
        response.setCostLedgers(BeanUtils.toBean(detail.getCostLedgers(),
                ProjectOutsourcingReconciliationRespVO.CostLedger.class));
        response.setOperationLogs(BeanUtils.toBean(detail.getOperationLogs(),
                ProjectOutsourcingReconciliationRespVO.OperationLog.class));
        responseAssembler.fillReconciliations(Collections.singletonList(response));
        return success(projectNameAssembler.fill(response));
    }

    private List<ProjectOutsourcingReconciliationRespVO.LossAllocation> toLossAllocations(
            ProjectOutsourcingReconciliationDetailDTO detail) {
        List<ProjectOutsourcingReconciliationRespVO.LossAllocation> result = new ArrayList<>();
        detail.getLossAllocations().forEach(value -> {
            ProjectOutsourcingReconciliationRespVO.LossAllocation allocation = BeanUtils.toBean(
                    value, ProjectOutsourcingReconciliationRespVO.LossAllocation.class);
            allocation.setLossId(value.getOutflowItemId());
            result.add(allocation);
        });
        return result;
    }

    @GetMapping("/page")
    @Operation(summary = "Get outsourcing reconciliation page")
    public CommonResult<PageResult<ProjectOutsourcingReconciliationRespVO>> getReconciliationPage(
            @Valid ProjectOutsourcingReconciliationPageReqVO request) {
        ProjectOutsourcingReconciliationPageDTO pageRequest =
                BeanUtils.toBean(request, ProjectOutsourcingReconciliationPageDTO.class);
        PageResult<ProjectOutsourcingReconciliationDO> page =
                reconciliationService.getReconciliationPage(pageRequest);
        PageResult<ProjectOutsourcingReconciliationRespVO> response =
                BeanUtils.toBean(page, ProjectOutsourcingReconciliationRespVO.class);
        responseAssembler.fillReconciliations(response.getList());
        return success(projectNameAssembler.fill(response));
    }

    private ProjectOutsourcingReconciliationCreateDTO toCreateDTO(
            ProjectOutsourcingReconciliationCreateReqVO request) {
        ProjectOutsourcingReconciliationCreateDTO result =
                BeanUtils.toBean(request, ProjectOutsourcingReconciliationCreateDTO.class);
        result.setLosses(BeanUtils.toBean(request.getLosses(), ProjectOutsourcingReconciliationLossDTO.class));
        return result;
    }

    private ProjectOutsourcingReconciliationUpdateDTO toUpdateDTO(
            ProjectOutsourcingReconciliationUpdateReqVO request) {
        ProjectOutsourcingReconciliationUpdateDTO result =
                BeanUtils.toBean(request, ProjectOutsourcingReconciliationUpdateDTO.class);
        result.setLosses(BeanUtils.toBean(request.getLosses(), ProjectOutsourcingReconciliationLossDTO.class));
        return result;
    }

    private ProjectOutsourcingActionDTO toActionDTO(ProjectOutsourcingActionReqVO request) {
        return BeanUtils.toBean(request, ProjectOutsourcingActionDTO.class);
    }

}
