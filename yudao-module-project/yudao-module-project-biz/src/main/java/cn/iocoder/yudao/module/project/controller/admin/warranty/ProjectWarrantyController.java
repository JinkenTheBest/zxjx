package cn.iocoder.yudao.module.project.controller.admin.warranty;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import cn.iocoder.yudao.module.project.service.warranty.ProjectWarrantyService;
import cn.iocoder.yudao.module.project.service.warranty.ProjectWarrantyResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project warranty")
@RestController
@RequestMapping("/project/warranty")
@Validated
public class ProjectWarrantyController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectWarrantyService projectWarrantyService;

    @Resource
    private ProjectWarrantyResponseAssembler responseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create project warranty case")
    @PreAuthorize("@ss.hasPermission('project:warranty:create')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectWarrantyCreateReqVO reqVO) {
        return success(projectWarrantyService.createWarranty(getLoginUserId(), reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "Get project warranty case")
    @Parameter(name = "id", description = "Warranty case ID", required = true, example = "300")
    public CommonResult<ProjectWarrantyRespVO> get(@RequestParam("id") Long id) {
        ProjectWarrantyDO warranty = projectWarrantyService.getWarranty(id);
        return success(projectNameAssembler.fill(responseAssembler.fill(
                BeanUtils.toBean(warranty, ProjectWarrantyRespVO.class))));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project warranty page")
    public CommonResult<PageResult<ProjectWarrantyRespVO>> page(@Valid ProjectWarrantyPageReqVO pageReqVO) {
        PageResult<ProjectWarrantyDO> pageResult = projectWarrantyService.getWarrantyPage(pageReqVO);
        return success(projectNameAssembler.fill(responseAssembler.fill(
                BeanUtils.toBean(pageResult, ProjectWarrantyRespVO.class))));
    }

    @PostMapping("/open-case")
    @PreAuthorize("@ss.hasPermission('project:warranty:update')")
    public CommonResult<Boolean> openCase(@Valid @RequestBody ProjectWarrantyActionReqVO reqVO) {
        projectWarrantyService.openCase(getLoginUserId(), reqVO);
        return success(true);
    }

    @PostMapping("/start-handling")
    @PreAuthorize("@ss.hasPermission('project:warranty:update')")
    public CommonResult<Boolean> startHandling(@Valid @RequestBody ProjectWarrantyActionReqVO reqVO) {
        projectWarrantyService.startHandling(getLoginUserId(), reqVO);
        return success(true);
    }

    @PostMapping("/resolve")
    @PreAuthorize("@ss.hasPermission('project:warranty:update')")
    public CommonResult<Boolean> resolve(@Valid @RequestBody ProjectWarrantyActionReqVO reqVO) {
        projectWarrantyService.resolve(getLoginUserId(), reqVO);
        return success(true);
    }

    @PostMapping("/close")
    @PreAuthorize("@ss.hasPermission('project:warranty:update')")
    public CommonResult<Boolean> close(@Valid @RequestBody ProjectWarrantyActionReqVO reqVO) {
        projectWarrantyService.close(getLoginUserId(), reqVO);
        return success(true);
    }
}
