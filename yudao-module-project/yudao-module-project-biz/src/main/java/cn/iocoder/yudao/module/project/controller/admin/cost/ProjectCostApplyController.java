package cn.iocoder.yudao.module.project.controller.admin.cost;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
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
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;

@Tag(name = "管理后台 - 项目费用申请")
@RestController
@RequestMapping("/project/cost-apply")
@Validated
public class ProjectCostApplyController {

    @Resource
    private ProjectApplicationResponseAssembler applicationResponseAssembler;
    @Resource
    private ProjectApplicationActionAssembler applicationActionAssembler;

    @Resource
    private ProjectCostApplyService projectCostApplyService;

    @PostMapping("/create")
    @Operation(summary = "创建费用申请草稿")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:create')")
    public CommonResult<Long> createCostApply(@Valid @RequestBody ProjectCostApplySaveReqVO createReqVO) {
        return success(projectCostApplyService.createCostApply(getLoginUserId(), getLoginUserDeptId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新费用申请草稿")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:update')")
    public CommonResult<Boolean> updateCostApply(@Valid @RequestBody ProjectCostApplySaveReqVO updateReqVO) {
        projectCostApplyService.updateCostApply(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除费用申请草稿")
    @Parameter(name = "id", description = "费用申请 ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:delete')")
    public CommonResult<Boolean> deleteCostApply(@RequestParam("id") Long id) {
        projectCostApplyService.deleteCostApply(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/submit")
    @Operation(summary = "提交费用申请审批")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:update')")
    public CommonResult<Boolean> submitCostApply(@Valid @RequestBody ProjectApplicationSubmitReqVO submitReqVO) {
        projectCostApplyService.submitCostApply(getLoginUserId(), submitReqVO.getId(),
                submitReqVO.getStartUserSelectAssignees());
        return success(true);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "撤回未办理的费用申请")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:update')")
    public CommonResult<Boolean> withdrawCostApply(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "撤回原因不能为空")
            @Size(max = 500, message = "撤回原因不能超过 500 个字符") String reason) {
        projectCostApplyService.withdrawCostApply(getLoginUserId(), id, reason);
        return success(true);
    }

    @PostMapping("/change")
    @Operation(summary = "Change processing cost application")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:update')")
    public CommonResult<Long> changeCostApply(@Valid @RequestBody ProjectCostApplyChangeReqVO changeReqVO) {
        return success(projectCostApplyService.changeCostApply(getLoginUserId(), changeReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得费用申请明细")
    @Parameter(name = "id", description = "费用申请 ID", required = true, example = "1024")
    public CommonResult<ProjectCostApplyRespVO> getCostApply(@RequestParam("id") Long id) {
        ProjectCostApplyDO costApply = projectCostApplyService.validateCostApply(id);
        ProjectCostApplyRespVO response = applicationResponseAssembler.fillCosts(
                BeanUtils.toBean(costApply, ProjectCostApplyRespVO.class));
        return success(applicationActionAssembler.fillCost(getLoginUserId(), response));
    }

    @GetMapping("/version-chain")
    @Operation(summary = "获得费用申请版本链")
    @Parameter(name = "id", description = "费用申请 ID", required = true, example = "1024")
    public CommonResult<List<ProjectCostApplyRespVO>> getCostApplyVersionChain(@RequestParam("id") Long id) {
        List<ProjectCostApplyDO> versionChain = projectCostApplyService.getCostApplyVersionChain(id);
        List<ProjectCostApplyRespVO> responses = applicationResponseAssembler.fillCosts(
                BeanUtils.toBean(versionChain, ProjectCostApplyRespVO.class));
        return success(applicationActionAssembler.fillCosts(getLoginUserId(), responses));
    }

    @GetMapping("/page")
    @Operation(summary = "获得费用申请分页")
    public CommonResult<PageResult<ProjectCostApplyRespVO>> getCostApplyPage(
            @Valid ProjectCostApplyPageReqVO pageReqVO) {
        PageResult<ProjectCostApplyDO> pageResult = projectCostApplyService.getCostApplyPage(pageReqVO);
        PageResult<ProjectCostApplyRespVO> response = applicationResponseAssembler.fillCosts(
                BeanUtils.toBean(pageResult, ProjectCostApplyRespVO.class));
        applicationActionAssembler.fillCosts(getLoginUserId(), response.getList());
        return success(response);
    }

}
