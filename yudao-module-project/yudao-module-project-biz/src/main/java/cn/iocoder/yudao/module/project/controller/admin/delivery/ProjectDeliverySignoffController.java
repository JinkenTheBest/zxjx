package cn.iocoder.yudao.module.project.controller.admin.delivery;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.service.delivery.ProjectDeliverySignoffService;
import cn.iocoder.yudao.module.project.service.delivery.ProjectDeliverySignoffResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project delivery signoff")
@RestController
@RequestMapping("/project/delivery-signoff")
@Validated
public class ProjectDeliverySignoffController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectDeliverySignoffService projectDeliverySignoffService;

    @Resource
    private ProjectDeliverySignoffResponseAssembler responseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create project delivery signoff")
    @PreAuthorize("@ss.hasPermission('project:delivery-signoff:create')")
    public CommonResult<Long> createSignoff(@Valid @RequestBody ProjectDeliverySignoffSaveReqVO createReqVO) {
        return success(projectDeliverySignoffService.createSignoff(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update pending project delivery signoff")
    @PreAuthorize("@ss.hasPermission('project:delivery-signoff:update')")
    public CommonResult<Boolean> updateSignoff(@Valid @RequestBody ProjectDeliverySignoffSaveReqVO updateReqVO) {
        projectDeliverySignoffService.updateSignoff(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm project delivery signoff")
    @PreAuthorize("@ss.hasPermission('project:delivery-signoff:update')")
    public CommonResult<Boolean> confirmSignoff(@RequestParam("id") Long id,
            @RequestParam(value = "reason", required = false)
            @Size(max = 500, message = "确认原因不能超过 500 个字符") String reason) {
        projectDeliverySignoffService.confirmSignoff(getLoginUserId(), id, reason);
        return success(true);
    }

    @PostMapping("/cancel")
    @Operation(summary = "Cancel pending project delivery signoff")
    @PreAuthorize("@ss.hasPermission('project:delivery-signoff:update')")
    public CommonResult<Boolean> cancelSignoff(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "取消原因不能为空")
            @Size(max = 500, message = "取消原因不能超过 500 个字符") String reason) {
        projectDeliverySignoffService.cancelSignoff(getLoginUserId(), id, reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project delivery signoff")
    @Parameter(name = "id", description = "Delivery signoff ID", required = true, example = "1024")
    public CommonResult<ProjectDeliverySignoffRespVO> getSignoff(@RequestParam("id") Long id) {
        ProjectDeliverySignoffDO signoff = projectDeliverySignoffService.validateDeliverySignoff(id);
        return success(projectNameAssembler.fill(responseAssembler.fill(
                BeanUtils.toBean(signoff, ProjectDeliverySignoffRespVO.class))));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project delivery signoff page")
    public CommonResult<PageResult<ProjectDeliverySignoffRespVO>> getSignoffPage(
            @Valid ProjectDeliverySignoffPageReqVO pageReqVO) {
        PageResult<ProjectDeliverySignoffDO> pageResult =
                projectDeliverySignoffService.getDeliverySignoffPage(pageReqVO);
        return success(projectNameAssembler.fill(responseAssembler.fill(
                BeanUtils.toBean(pageResult, ProjectDeliverySignoffRespVO.class))));
    }

}
