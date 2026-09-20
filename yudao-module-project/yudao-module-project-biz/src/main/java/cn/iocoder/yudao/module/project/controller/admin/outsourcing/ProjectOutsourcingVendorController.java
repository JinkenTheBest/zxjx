package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingVendorPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingVendorRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingVendorSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project outsourcing vendor")
@RestController
@RequestMapping("/project/outsourcing/vendor")
@Validated
public class ProjectOutsourcingVendorController {

    @Resource
    private ProjectOutsourcingVendorService vendorService;

    @PostMapping("/create")
    @Operation(summary = "Create outsourcing vendor")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-vendor:create')")
    public CommonResult<Long> createVendor(@Valid @RequestBody ProjectOutsourcingVendorSaveReqVO request) {
        return success(vendorService.createVendor(
                BeanUtils.toBean(request, ProjectOutsourcingVendorSaveDTO.class), getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "Update outsourcing vendor")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-vendor:update')")
    public CommonResult<Boolean> updateVendor(@Valid @RequestBody ProjectOutsourcingVendorSaveReqVO request) {
        vendorService.updateVendor(BeanUtils.toBean(request, ProjectOutsourcingVendorSaveDTO.class), getLoginUserId());
        return success(true);
    }

    @PostMapping("/disable")
    @Operation(summary = "Disable outsourcing vendor")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-vendor:update')")
    public CommonResult<Boolean> disableVendor(@RequestParam("id") @Positive Long id,
                                                @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        vendorService.disableVendor(id, BeanUtils.toBean(request, ProjectOutsourcingActionDTO.class),
                getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete outsourcing vendor")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-vendor:delete')")
    public CommonResult<Boolean> deleteVendor(@RequestParam("id") @Positive Long id,
                                               @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        vendorService.deleteVendor(id, BeanUtils.toBean(request, ProjectOutsourcingActionDTO.class),
                getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get outsourcing vendor")
    public CommonResult<ProjectOutsourcingVendorRespVO> getVendor(@RequestParam("id") @Positive Long id) {
        return success(BeanUtils.toBean(vendorService.getVendor(id), ProjectOutsourcingVendorRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get outsourcing vendor page")
    public CommonResult<PageResult<ProjectOutsourcingVendorRespVO>> getVendorPage(
            @Valid ProjectOutsourcingVendorPageReqVO request) {
        ProjectOutsourcingVendorPageDTO pageRequest =
                BeanUtils.toBean(request, ProjectOutsourcingVendorPageDTO.class);
        PageResult<ProjectOutsourcingVendorDO> page = vendorService.getVendorPage(pageRequest);
        return success(BeanUtils.toBean(page, ProjectOutsourcingVendorRespVO.class));
    }

}
