package cn.iocoder.yudao.module.project.controller.admin.stockcost;

import cn.iocoder.yudao.framework.common.pojo.*;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import cn.iocoder.yudao.module.project.service.stockcost.*;
import cn.iocoder.yudao.module.project.service.approval.ProjectStockCostAdjustmentApprovalHelper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentCommandReqVO.id;

@RestController @Validated @RequestMapping("/project/stock-cost-adjustment")
public class ProjectStockCostAdjustmentController {
    @Resource private ProjectStockCostAdjustmentQueryService queryService;
    @Resource private ProjectStockCostAdjustmentApplicationService applicationService;
    @Resource private ProjectStockCostAdjustmentProcessService processService;
    @Resource private ProjectStockCostAdjustmentApprovalHelper approvalHelper;
    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:query')")
    public CommonResult<PageResult<Summary>> page(@Valid ProjectStockCostAdjustmentPageReqVO q){return success(queryService.page(q,getLoginUserId()));}
    @GetMapping("/source-page") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:create')")
    public CommonResult<PageResult<Source>> sources(@Valid ProjectStockCostAdjustmentPageReqVO q){return success(queryService.sources(q,getLoginUserId()));}
    @GetMapping("/get") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:query')")
    public CommonResult<Detail> get(@RequestParam("id") String value){return success(approvalHelper.detail(id(value),getLoginUserId(),null));}
    @GetMapping("/submit-preview") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:submit')")
    public CommonResult<Detail> submitPreview(@RequestParam("id") String value){return success(approvalHelper.submitPreview(id(value),getLoginUserId()));}
    @GetMapping("/next-approval-nodes") @PreAuthorize("@ss.hasAnyPermissions('project:stock-cost-adjustment:check','project:stock-cost-adjustment:finance')")
    public CommonResult<Detail> nextApprovalNodes(@RequestParam("id") String value,@RequestParam("taskId") String taskId){return success(approvalHelper.nextApprovalNodes(id(value),taskId,getLoginUserId()));}
    @PostMapping("/create") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:create')")
    public CommonResult<String> create(@RequestBody ProjectStockCostAdjustmentCommandReqVO.Save q){return success(String.valueOf(applicationService.createDraft(q.command(false),getLoginUserId())));}
    @PutMapping("/update") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:update')")
    public CommonResult<Boolean> update(@RequestBody ProjectStockCostAdjustmentCommandReqVO.Save q){applicationService.updateDraft(q.command(true),getLoginUserId());return success(true);}
    @DeleteMapping("/delete") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:update')")
    public CommonResult<Boolean> delete(@RequestParam("id") String value){applicationService.deleteDraft(id(value),getLoginUserId());return success(true);}
    @PostMapping("/submit") @PreAuthorize("@ss.hasPermission('project:stock-cost-adjustment:submit')")
    public CommonResult<String> submit(@RequestBody ProjectStockCostAdjustmentCommandReqVO.Submit q){return success(applicationService.submit(q.command(),getLoginUserId()));}
    @PutMapping("/approve") @PreAuthorize("@ss.hasAnyPermissions('project:stock-cost-adjustment:check','project:stock-cost-adjustment:finance')")
    public CommonResult<ActionResult> approve(@RequestBody ProjectStockCostAdjustmentCommandReqVO.Action q){String status=processService.approve(q.command(),getLoginUserId());ActionResult result=new ActionResult();result.setStatus(status);result.setStatusName(ProjectStockCostAdjustmentQueryService.statusName(status));return success(result);}
    @PutMapping("/reject") @PreAuthorize("@ss.hasAnyPermissions('project:stock-cost-adjustment:check','project:stock-cost-adjustment:finance')")
    public CommonResult<Boolean> reject(@RequestBody ProjectStockCostAdjustmentCommandReqVO.Action q){processService.reject(q.command(),getLoginUserId());return success(true);}
}
