package cn.iocoder.yudao.module.project.controller.admin.purchase;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundCompanySourceService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundDetailQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
@RestController
@RequestMapping("/project/purchase-inbound")
@Validated
public class ProjectPurchaseInboundController {
    @Resource private ProjectPurchaseInboundService service;
    @Resource private ProjectPurchaseInboundCompanySourceService companySourceService;
    @Resource private ProjectPurchaseInboundDetailQueryService detailQueryService;
    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:create')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectPurchaseInboundSaveReqVO req) {
        return success(service.create(req, getLoginUserId()));
    }
    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody ProjectPurchaseInboundSaveReqVO req) {
        service.update(req, getLoginUserId()); return success(true);
    }
    @DeleteMapping("/delete")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        service.delete(id, getLoginUserId()); return success(true);
    }
    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<Boolean> confirm(@RequestParam("id") Long id) {
        service.confirm(id, getLoginUserId()); return success(true);
    }
    @PostMapping("/reverse")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<Boolean> reverse(@RequestParam("id") Long id, @RequestParam("reason") String reason) {
        throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,
                "入库数量冲销失败：请通过入库数量冲销申请提交审批");
    }
    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:query')")
    public CommonResult<ProjectPurchaseInboundRespVO> get(@RequestParam("id") Long id) { return success(detailQueryService.get(id)); }
    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:query')")
    public CommonResult<PageResult<ProjectPurchaseInboundRespVO>> page(@Valid ProjectPurchaseInboundPageReqVO req) { return success(service.page(req)); }
    @GetMapping("/plan-items")
    @PreAuthorize("@ss.hasAnyPermissions('project:product-inbound:create', 'project:product-inbound:update', 'project:product-inbound:query')")
    public CommonResult<List<ProjectPurchasePlanItemRespVO>> planItems(@RequestParam("planApprovalId") Long planId,
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam("ownerType") String ownerType) { return success(service.planItems(planId, projectId, ownerType)); }
    @GetMapping("/plan-projects")
    @PreAuthorize("@ss.hasAnyPermissions('project:product-inbound:create', 'project:product-inbound:update', 'project:product-inbound:query')")
    public CommonResult<List<ProjectPurchasePlanProjectRespVO>> planProjects(@RequestParam("planApprovalId") Long planId,
            @RequestParam(value = "ownerType", defaultValue = "PROJECT") String ownerType,
            @RequestParam(value = "includeReceiptStatus", defaultValue = "false") boolean includeReceiptStatus) {
        return success(service.planProjects(planId, ownerType, includeReceiptStatus));
    }

    @PreAuthorize("@ss.hasAnyPermissions('project:product-inbound:create', 'project:product-inbound:update', 'project:product-inbound:query')")
    public CommonResult<List<ProjectPurchasePlanProjectRespVO>> planProjects(Long planId, String ownerType) {
        return success(service.planProjects(planId, ownerType));
    }

    @GetMapping("/company-source-page")
    @PreAuthorize("@ss.hasAnyPermissions('project:product-inbound:create', 'project:product-inbound:update', 'project:product-inbound:query')")
    public CommonResult<PageResult<ProjectPurchaseInboundCompanySourceRespVO>> companySourcePage(
            @Valid ProjectPurchaseInboundCompanySourcePageReqVO req) {
        return success(companySourceService.page(req));
    }
}

