package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundPageReqVO;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOutboundQueryService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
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
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;

@Tag(name = "管理后台 - 项目领料申请")
@RestController
@RequestMapping("/project/material-requisition")
@Validated
public class ProjectMaterialRequisitionController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler materialResponseAssembler;
    @Resource
    private ProjectApplicationActionAssembler applicationActionAssembler;

    @Resource
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;
    @Resource
    private ProjectMaterialRequisitionOutboundQueryService outboundQueryService;

    @PostMapping("/create")
    @Operation(summary = "创建领料申请草稿")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:create')")
    public CommonResult<Long> createMaterialRequisition(
            @Valid @RequestBody ProjectMaterialRequisitionSaveReqVO createReqVO) {
        return success(projectMaterialRequisitionService.createMaterialRequisition(
                getLoginUserId(), getLoginUserDeptId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新领料申请草稿")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:update')")
    public CommonResult<Boolean> updateMaterialRequisition(
            @Valid @RequestBody ProjectMaterialRequisitionSaveReqVO updateReqVO) {
        projectMaterialRequisitionService.updateMaterialRequisition(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除领料申请草稿")
    @Parameter(name = "id", description = "领料申请 ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:delete')")
    public CommonResult<Boolean> deleteMaterialRequisition(@RequestParam("id") Long id) {
        projectMaterialRequisitionService.deleteMaterialRequisition(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/submit")
    @Operation(summary = "提交领料申请审批")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:update')")
    public CommonResult<Boolean> submitMaterialRequisition(
            @Valid @RequestBody ProjectApplicationSubmitReqVO submitReqVO) {
        projectMaterialRequisitionService.submitMaterialRequisition(getLoginUserId(), submitReqVO.getId(),
                submitReqVO.getStartUserSelectAssignees());
        return success(true);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "撤回未办理的领料申请")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:update')")
    public CommonResult<Boolean> withdrawMaterialRequisition(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "撤回原因不能为空")
            @Size(max = 500, message = "撤回原因不能超过 500 个字符") String reason) {
        projectMaterialRequisitionService.withdrawMaterialRequisition(getLoginUserId(), id, reason);
        return success(true);
    }

    @PostMapping("/change")
    @Operation(summary = "Change processing material requisition")
    @PreAuthorize("@ss.hasPermission('project:material-requisition:update')")
    public CommonResult<Long> changeMaterialRequisition(
            @Valid @RequestBody ProjectMaterialRequisitionChangeReqVO changeReqVO) {
        return success(projectMaterialRequisitionService.changeMaterialRequisition(getLoginUserId(), changeReqVO));
    }

    @GetMapping("/get")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Operation(summary = "获得领料申请明细")
    @Parameter(name = "id", description = "领料申请 ID", required = true, example = "1024")
    public CommonResult<ProjectMaterialRequisitionRespVO> getMaterialRequisition(@RequestParam("id") Long id) {
        ProjectMaterialRequisitionDO requisition = projectMaterialRequisitionService.validateMaterialRequisition(id);
        List<ProjectMaterialRequisitionItemDO> items =
                projectMaterialRequisitionService.getMaterialRequisitionItemList(id);
        ProjectMaterialRequisitionRespVO respVO = BeanUtils.toBean(requisition,
                ProjectMaterialRequisitionRespVO.class);
        respVO.setItems(BeanUtils.toBean(items, ProjectMaterialRequisitionRespVO.Item.class));
        outboundQueryService.fillSummaries(Collections.singletonList(respVO));
        return success(applicationActionAssembler.fillMaterial(getLoginUserId(),
                materialResponseAssembler.fill(respVO)));
    }

    @GetMapping("/version-chain")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Operation(summary = "获得领料申请版本链")
    @Parameter(name = "id", description = "领料申请 ID", required = true, example = "1024")
    public CommonResult<List<ProjectMaterialRequisitionRespVO>> getMaterialRequisitionVersionChain(
            @RequestParam("id") Long id) {
        List<ProjectMaterialRequisitionDO> versionChain =
                projectMaterialRequisitionService.getMaterialRequisitionVersionChain(id);
        List<ProjectMaterialRequisitionRespVO> responses = materialResponseAssembler.fill(
                BeanUtils.toBean(versionChain, ProjectMaterialRequisitionRespVO.class));
        outboundQueryService.fillSummaries(responses);
        return success(applicationActionAssembler.fillMaterials(getLoginUserId(), responses));
    }

    @GetMapping("/page")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Operation(summary = "获得领料申请分页")
    public CommonResult<PageResult<ProjectMaterialRequisitionRespVO>> getMaterialRequisitionPage(
            @Valid ProjectMaterialRequisitionPageReqVO pageReqVO) {
        PageResult<ProjectMaterialRequisitionDO> pageResult =
                projectMaterialRequisitionService.getMaterialRequisitionPage(pageReqVO);
        PageResult<ProjectMaterialRequisitionRespVO> response = materialResponseAssembler.fill(
                BeanUtils.toBean(pageResult, ProjectMaterialRequisitionRespVO.class));
        outboundQueryService.fillSummaries(response.getList());
        applicationActionAssembler.fillMaterials(getLoginUserId(), response.getList());
        return success(response);
    }

    @GetMapping("/outbound")
    @Operation(summary = "查询原领料单出库事实")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CommonResult<ProjectMaterialRequisitionOutboundRespVO> getMaterialRequisitionOutbound(
            @RequestParam("id") Long id, @RequestParam(value = "warehouseId", required = false) Long warehouseId) {
        return success(outboundQueryService.getOutbound(id, warehouseId));
    }

    @GetMapping("/outbound-page")
    @Operation(summary = "按本仓实际出库来源单分页")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CommonResult<PageResult<ProjectMaterialRequisitionOutboundRespVO>> getMaterialRequisitionOutboundPage(
            @Valid ProjectMaterialRequisitionOutboundPageReqVO pageReqVO) {
        return success(outboundQueryService.getOutboundPage(pageReqVO));
    }

}
