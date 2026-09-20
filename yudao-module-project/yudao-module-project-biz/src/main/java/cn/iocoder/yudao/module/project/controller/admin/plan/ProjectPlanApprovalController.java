package cn.iocoder.yudao.module.project.controller.admin.plan;

import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 项目计划审批")
@RestController
@RequestMapping("/project/plan-approval")
@Validated
public class ProjectPlanApprovalController {

    @Resource
    private ProjectApplicationResponseAssembler applicationResponseAssembler;
    @Resource
    private ProjectApplicationActionAssembler applicationActionAssembler;

    @Resource
    private ProjectPlanApprovalService projectPlanApprovalService;
    @Resource
    private ProjectPlanPurchaseItemService purchaseItemService;

    @PostMapping("/create")
    @Operation(summary = "创建计划审批草稿")
    @PreAuthorize("@ss.hasPermission('project:plan-approval:create')")
    public CommonResult<Long> createPlanApproval(@Valid @RequestBody ProjectPlanApprovalSaveReqVO createReqVO) {
        return success(projectPlanApprovalService.createPlanApproval(getLoginUserId(), getLoginUserDeptId(),
                createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新计划审批草稿")
    @PreAuthorize("@ss.hasPermission('project:plan-approval:update')")
    public CommonResult<Boolean> updatePlanApproval(@Valid @RequestBody ProjectPlanApprovalSaveReqVO updateReqVO) {
        projectPlanApprovalService.updatePlanApproval(getLoginUserId(), getLoginUserDeptId(), updateReqVO);
        return success(true);
    }

    @PostMapping("/submit")
    @Operation(summary = "提交计划审批")
    @PreAuthorize("@ss.hasPermission('project:plan-approval:update')")
    public CommonResult<Boolean> submitPlanApproval(@Valid @RequestBody ProjectApplicationSubmitReqVO submitReqVO) {
        projectPlanApprovalService.submitPlanApproval(getLoginUserId(), getLoginUserDeptId(), submitReqVO.getId(),
                submitReqVO.getStartUserSelectAssignees());
        return success(true);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "撤回计划审批")
    @PreAuthorize("@ss.hasPermission('project:plan-approval:update')")
    public CommonResult<Boolean> withdrawPlanApproval(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "撤回原因不能为空")
            @Size(max = 500, message = "撤回原因不能超过 500 个字符") String reason) {
        projectPlanApprovalService.withdrawPlanApproval(getLoginUserId(), getLoginUserDeptId(), id, reason);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除计划审批草稿")
    @PreAuthorize("@ss.hasPermission('project:plan-approval:delete')")
    public CommonResult<Boolean> deletePlanApproval(@RequestParam("id") Long id) {
        projectPlanApprovalService.deletePlanApproval(getLoginUserId(), getLoginUserDeptId(), id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得计划审批明细")
    @Parameter(name = "id", description = "计划审批 ID", required = true, example = "1024")
    public CommonResult<ProjectPlanApprovalRespVO> getPlanApproval(@RequestParam("id") Long id) {
        ProjectPlanApprovalDO planApproval = projectPlanApprovalService.validatePlanApproval(id);
        ProjectPlanApprovalRespVO response = applicationResponseAssembler.fillPlans(
                BeanUtils.toBean(planApproval, ProjectPlanApprovalRespVO.class));
        response.setPurchaseItems(purchaseItemService.getItems(id));
        return success(applicationActionAssembler.fillPlan(getLoginUserId(), response));
    }

    @GetMapping("/my-page")
    @Operation(summary = "获得本人计划申请分页")
    public CommonResult<PageResult<ProjectPlanApprovalRespVO>> getMyPlanApprovalPage(
            @Valid ProjectPlanApprovalPageReqVO pageReqVO) {
        PageResult<ProjectPlanApprovalDO> pageResult = projectPlanApprovalService.getMyPlanApprovalPage(pageReqVO);
        PageResult<ProjectPlanApprovalRespVO> response = applicationResponseAssembler.fillPlans(
                BeanUtils.toBean(pageResult, ProjectPlanApprovalRespVO.class));
        applicationActionAssembler.fillPlans(getLoginUserId(), response.getList());
        return success(response);
    }

    @GetMapping("/page")
    @Operation(summary = "获得计划审批分页")
    public CommonResult<PageResult<ProjectPlanApprovalRespVO>> getPlanApprovalPage(
            @Valid ProjectPlanApprovalPageReqVO pageReqVO) {
        PageResult<ProjectPlanApprovalDO> pageResult = projectPlanApprovalService.getPlanApprovalPage(pageReqVO);
        PageResult<ProjectPlanApprovalRespVO> response = applicationResponseAssembler.fillPlans(
                BeanUtils.toBean(pageResult, ProjectPlanApprovalRespVO.class));
        applicationActionAssembler.fillPlans(getLoginUserId(), response.getList());
        return success(response);
    }

}
