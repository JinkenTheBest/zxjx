package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileCostApplyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileMaterialRequisitionCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOutboundQueryService;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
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
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Mobile - Project application")
@RestController
@RequestMapping("/project/mobile")
@Validated
public class ProjectMobileApplyController {

    @Resource
    private ProjectApplicationResponseAssembler applicationResponseAssembler;
    @Resource
    private ProjectApplicationActionAssembler applicationActionAssembler;

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler materialResponseAssembler;

    @Resource
    private ProjectCostApplyService projectCostApplyService;
    @Resource
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;
    @Resource
    private ProjectMaterialRequisitionOutboundQueryService outboundQueryService;
    @Resource
    private PermissionCommonApi permissionApi;

    private <T> T readApplication(Function<Boolean, T> reader) {
        boolean admin = permissionApi.hasAnyRoles(getLoginUserId(), "tenant_admin", "super_admin");
        return admin ? DataPermissionUtils.executeIgnore(() -> reader.apply(true)) : reader.apply(false);
    }

    @GetMapping("/cost-apply/page")
    @Operation(summary = "Get my cost application page")
    public CommonResult<PageResult<ProjectCostApplyRespVO>> getMyCostApplyPage(
            @Valid ProjectCostApplyPageReqVO pageReqVO) {
        return readApplication(admin -> {
            PageResult<ProjectCostApplyDO> pageResult = admin
                    ? projectCostApplyService.getCostApplyPage(pageReqVO)
                    : projectCostApplyService.getMyCostApplyPage(getLoginUserId(), pageReqVO);
            PageResult<ProjectCostApplyRespVO> response = applicationResponseAssembler.fillCosts(
                    BeanUtils.toBean(pageResult, ProjectCostApplyRespVO.class));
            applicationActionAssembler.fillCosts(getLoginUserId(), response.getList());
            return success(response);
        });
    }

    @GetMapping("/cost-apply/get")
    @Operation(summary = "Get my cost application")
    @Parameter(name = "id", description = "Cost application ID", required = true, example = "1024")
    public CommonResult<ProjectCostApplyRespVO> getMyCostApply(@RequestParam("id") Long id) {
        return readApplication(admin -> {
            ProjectCostApplyDO costApply = admin ? projectCostApplyService.validateCostApply(id)
                    : projectCostApplyService.getMyCostApply(getLoginUserId(), id);
            ProjectCostApplyRespVO response = applicationResponseAssembler.fillCosts(
                    BeanUtils.toBean(costApply, ProjectCostApplyRespVO.class));
            return success(applicationActionAssembler.fillCost(getLoginUserId(), response));
        });
    }

    @PostMapping("/cost-apply/create")
    @Operation(summary = "Create my cost application")
    public CommonResult<Long> createMyCostApply(
            @Valid @RequestBody ProjectMobileCostApplyCreateReqVO createReqVO) {
        Long loginUserId = getLoginUserId();
        Long loginDeptId = getLoginUserDeptId();
        ProjectCostApplySaveReqVO saveReqVO = BeanUtils.toBean(createReqVO, ProjectCostApplySaveReqVO.class);
        saveReqVO.setApplicantUserId(loginUserId);
        saveReqVO.setApplicantDeptId(loginDeptId);
        return success(projectCostApplyService.createMyCostApply(loginUserId, loginDeptId, saveReqVO));
    }

    @PostMapping("/cost-apply/submit")
    @Operation(summary = "Submit my cost application")
    public CommonResult<Boolean> submitMyCostApply(@Valid @RequestBody ProjectApplicationSubmitReqVO submitReqVO) {
        projectCostApplyService.submitMyCostApply(getLoginUserId(), submitReqVO.getId(),
                submitReqVO.getStartUserSelectAssignees());
        return success(true);
    }

    @DeleteMapping("/cost-apply/delete")
    @Operation(summary = "Delete my cost application draft")
    @PreAuthorize("@ss.hasPermission('project:cost-apply:delete')")
    public CommonResult<Boolean> deleteMyCostApply(@RequestParam("id") Long id) {
        projectCostApplyService.deleteCostApply(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/cost-apply/withdraw")
    @Operation(summary = "Withdraw my cost application")
    public CommonResult<Boolean> withdrawMyCostApply(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "Withdraw reason cannot be empty")
            @Size(max = 500, message = "Withdraw reason cannot exceed 500 characters") String reason) {
        projectCostApplyService.withdrawCostApply(getLoginUserId(), id, reason);
        return success(true);
    }

    @GetMapping("/cost-apply/version-chain")
    @Operation(summary = "Get my cost application version chain")
    @Parameter(name = "id", description = "Cost application ID", required = true, example = "1024")
    public CommonResult<List<ProjectCostApplyRespVO>> getMyCostApplyVersionChain(@RequestParam("id") Long id) {
        return readApplication(admin -> {
            List<ProjectCostApplyDO> versionChain = admin ? projectCostApplyService.getCostApplyVersionChain(id)
                    : projectCostApplyService.getMyCostApplyVersionChain(getLoginUserId(), id);
            List<ProjectCostApplyRespVO> responses = applicationResponseAssembler.fillCosts(
                    BeanUtils.toBean(versionChain, ProjectCostApplyRespVO.class));
            return success(applicationActionAssembler.fillCosts(getLoginUserId(), responses));
        });
    }

    @GetMapping("/material-requisition/page")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Operation(summary = "Get my material requisition page")
    public CommonResult<PageResult<ProjectMaterialRequisitionRespVO>> getMyMaterialRequisitionPage(
            @Valid ProjectMaterialRequisitionPageReqVO pageReqVO) {
        return readApplication(admin -> {
            PageResult<ProjectMaterialRequisitionDO> pageResult = admin
                    ? projectMaterialRequisitionService.getMaterialRequisitionPage(pageReqVO)
                    : projectMaterialRequisitionService.getMyMaterialRequisitionPage(getLoginUserId(), pageReqVO);
            PageResult<ProjectMaterialRequisitionRespVO> response = materialResponseAssembler.fill(
                    BeanUtils.toBean(pageResult, ProjectMaterialRequisitionRespVO.class));
            outboundQueryService.fillSummaries(response.getList());
            applicationActionAssembler.fillMaterials(getLoginUserId(), response.getList());
            return success(response);
        });
    }

    @GetMapping("/material-requisition/get")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Operation(summary = "Get my material requisition")
    @Parameter(name = "id", description = "Material requisition ID", required = true, example = "1024")
    public CommonResult<ProjectMaterialRequisitionRespVO> getMyMaterialRequisition(@RequestParam("id") Long id) {
        return readApplication(admin -> {
            ProjectMaterialRequisitionDO requisition = admin
                    ? projectMaterialRequisitionService.validateMaterialRequisition(id)
                    : projectMaterialRequisitionService.getMyMaterialRequisition(getLoginUserId(), id);
            List<ProjectMaterialRequisitionItemDO> items =
                    projectMaterialRequisitionService.getMaterialRequisitionItemList(id);
            ProjectMaterialRequisitionRespVO respVO = BeanUtils.toBean(requisition,
                    ProjectMaterialRequisitionRespVO.class);
            respVO.setItems(BeanUtils.toBean(items, ProjectMaterialRequisitionRespVO.Item.class));
            outboundQueryService.fillSummaries(Collections.singletonList(respVO));
            return success(applicationActionAssembler.fillMaterial(getLoginUserId(),
                    materialResponseAssembler.fill(respVO)));
        });
    }

    @PostMapping("/material-requisition/create")
    @Operation(summary = "Create my material requisition")
    public CommonResult<Long> createMyMaterialRequisition(
            @Valid @RequestBody ProjectMobileMaterialRequisitionCreateReqVO createReqVO) {
        Long loginUserId = getLoginUserId();
        Long loginDeptId = getLoginUserDeptId();
        ProjectMaterialRequisitionSaveReqVO saveReqVO = BeanUtils.toBean(createReqVO,
                ProjectMaterialRequisitionSaveReqVO.class);
        saveReqVO.setApplicantUserId(loginUserId);
        saveReqVO.setApplicantDeptId(loginDeptId);
        return success(projectMaterialRequisitionService.createMyMaterialRequisition(loginUserId, loginDeptId,
                saveReqVO));
    }

    @PutMapping("/material-requisition/update")
    @Operation(summary = "Update my material requisition draft")
    public CommonResult<Boolean> updateMyMaterialRequisition(
            @RequestParam("id") Long id,
            @Valid @RequestBody ProjectMobileMaterialRequisitionCreateReqVO updateReqVO) {
        Long loginUserId = getLoginUserId();
        Long loginDeptId = getLoginUserDeptId();
        ProjectMaterialRequisitionSaveReqVO saveReqVO = BeanUtils.toBean(updateReqVO,
                ProjectMaterialRequisitionSaveReqVO.class);
        saveReqVO.setId(id);
        saveReqVO.setApplicantUserId(loginUserId);
        saveReqVO.setApplicantDeptId(loginDeptId);
        projectMaterialRequisitionService.updateMyMaterialRequisition(loginUserId, saveReqVO);
        return success(true);
    }

    @PostMapping("/material-requisition/submit")
    @Operation(summary = "Submit my material requisition")
    public CommonResult<Boolean> submitMyMaterialRequisition(
            @Valid @RequestBody ProjectApplicationSubmitReqVO submitReqVO) {
        projectMaterialRequisitionService.submitMyMaterialRequisition(getLoginUserId(), submitReqVO.getId(),
                submitReqVO.getStartUserSelectAssignees());
        return success(true);
    }

    @DeleteMapping("/material-requisition/delete")
    @Operation(summary = "Delete my material requisition draft")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:delete')")
    public CommonResult<Boolean> deleteMyMaterialRequisition(@RequestParam("id") Long id) {
        projectMaterialRequisitionService.deleteMaterialRequisition(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/material-requisition/withdraw")
    @Operation(summary = "Withdraw my material requisition")
    public CommonResult<Boolean> withdrawMyMaterialRequisition(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "Withdraw reason cannot be empty")
            @Size(max = 500, message = "Withdraw reason cannot exceed 500 characters") String reason) {
        projectMaterialRequisitionService.withdrawMyMaterialRequisition(getLoginUserId(), id, reason);
        return success(true);
    }

    @GetMapping("/material-requisition/version-chain")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Operation(summary = "Get my material requisition version chain")
    @Parameter(name = "id", description = "Material requisition ID", required = true, example = "1024")
    public CommonResult<List<ProjectMaterialRequisitionRespVO>> getMyMaterialRequisitionVersionChain(
            @RequestParam("id") Long id) {
        return readApplication(admin -> {
            List<ProjectMaterialRequisitionDO> versionChain = admin
                    ? projectMaterialRequisitionService.getMaterialRequisitionVersionChain(id)
                    : projectMaterialRequisitionService.getMyMaterialRequisitionVersionChain(getLoginUserId(), id);
            List<ProjectMaterialRequisitionRespVO> responses = materialResponseAssembler.fill(
                    BeanUtils.toBean(versionChain, ProjectMaterialRequisitionRespVO.class));
            outboundQueryService.fillSummaries(responses);
            return success(applicationActionAssembler.fillMaterials(getLoginUserId(), responses));
        });
    }

    @GetMapping("/material-requisition/outbound")
    @Operation(summary = "查询本人领料单出库事实")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CommonResult<ProjectMaterialRequisitionOutboundRespVO> getMyMaterialRequisitionOutbound(@RequestParam("id") Long id) {
        return readApplication(admin -> success(admin ? outboundQueryService.getOutbound(id, null)
                : outboundQueryService.getMyOutbound(getLoginUserId(), id)));
    }

}
