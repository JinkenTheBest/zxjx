package cn.iocoder.yudao.module.project.controller.admin.approval;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTraceRespVO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalTraceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 业务审批轨迹")
@RestController
@RequestMapping("/project/approval/trace")
@Validated
public class ProjectApprovalTraceController {

    @Resource
    private ProjectApprovalTraceService traceService;
    @Resource
    private PermissionCommonApi permissionApi;

    @GetMapping("/cost-apply")
    @Operation(summary = "获得费用申请审批轨迹")
    @Parameter(name = "id", description = "费用申请编号", required = true)
    public CommonResult<ProjectApprovalTraceRespVO> getCostApplyTrace(@RequestParam("id") Long id) {
        return success(traceService.getCostApplyTrace(getLoginUserId(), id));
    }

    @GetMapping("/material-requisition")
    @Operation(summary = "获得领料申请审批轨迹")
    @Parameter(name = "id", description = "领料申请编号", required = true)
    public CommonResult<ProjectApprovalTraceRespVO> getMaterialRequisitionTrace(@RequestParam("id") Long id) {
        return success(traceService.getMaterialRequisitionTrace(getLoginUserId(), id));
    }

    @GetMapping("/plan-approval")
    @Operation(summary = "获得计划审批轨迹")
    @Parameter(name = "id", description = "计划审批编号", required = true)
    public CommonResult<ProjectApprovalTraceRespVO> getPlanApprovalTrace(@RequestParam("id") Long id) {
        Long userId = getLoginUserId();
        if (isAdministrator(userId)) {
            return success(DataPermissionUtils.executeIgnore(() -> traceService.getPlanApprovalTrace(userId, id)));
        }
        return success(traceService.getPlanApprovalTrace(userId, id));
    }

    @GetMapping("/outsourcing-order")
    @Operation(summary = "获得外协订单关联计划审批轨迹")
    @Parameter(name = "id", description = "外协订单编号", required = true)
    public CommonResult<ProjectApprovalTraceRespVO> getOutsourcingOrderTrace(@RequestParam("id") Long id) {
        return success(traceService.getOutsourcingOrderTrace(getLoginUserId(), id));
    }

    @GetMapping("/my-cost-apply")
    @Operation(summary = "获得本人费用申请审批轨迹")
    @Parameter(name = "id", description = "费用申请编号", required = true)
    @PreAuthorize("isAuthenticated()")
    public CommonResult<ProjectApprovalTraceRespVO> getMyCostApplyTrace(@RequestParam("id") Long id) {
        Long userId = getLoginUserId();
        if (isAdministrator(userId)) {
            return success(DataPermissionUtils.executeIgnore(() -> traceService.getCostApplyTrace(userId, id)));
        }
        return success(traceService.getMyCostApplyTrace(userId, id));
    }

    @GetMapping("/my-material-requisition")
    @Operation(summary = "获得本人领料申请审批轨迹")
    @Parameter(name = "id", description = "领料申请编号", required = true)
    @PreAuthorize("isAuthenticated()")
    public CommonResult<ProjectApprovalTraceRespVO> getMyMaterialRequisitionTrace(@RequestParam("id") Long id) {
        Long userId = getLoginUserId();
        if (isAdministrator(userId)) {
            return success(DataPermissionUtils.executeIgnore(() -> traceService.getMaterialRequisitionTrace(userId, id)));
        }
        return success(traceService.getMyMaterialRequisitionTrace(userId, id));
    }

    @GetMapping("/my-plan-approval")
    @Operation(summary = "获得本人计划或采购申请审批轨迹")
    @Parameter(name = "id", description = "计划审批编号", required = true)
    @PreAuthorize("isAuthenticated()")
    public CommonResult<ProjectApprovalTraceRespVO> getMyPlanApprovalTrace(@RequestParam("id") Long id) {
        Long userId = getLoginUserId();
        if (isAdministrator(userId)) {
            return success(DataPermissionUtils.executeIgnore(() -> traceService.getPlanApprovalTrace(userId, id)));
        }
        return success(traceService.getMyPlanApprovalTrace(userId, id));
    }

    private boolean isAdministrator(Long userId) {
        return permissionApi.hasAnyRoles(userId, "tenant_admin", "super_admin");
    }
}
