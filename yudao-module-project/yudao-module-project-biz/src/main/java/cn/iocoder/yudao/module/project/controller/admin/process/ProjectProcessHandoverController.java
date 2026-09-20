package cn.iocoder.yudao.module.project.controller.admin.process;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverRespVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverReviewReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverResponseAssembler;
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
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project process handover review")
@RestController
@RequestMapping("/project/process-handover")
@Validated
public class ProjectProcessHandoverController {

    @Resource
    private ProjectProcessHandoverResponseAssembler responseAssembler;

    @Resource
    private ProjectProcessHandoverService projectProcessHandoverService;

    @GetMapping("/management-page")
    @Operation(summary = "按数据权限查询工序交接管理列表")
    @PreAuthorize("@ss.hasPermission('project:process-handover:query')")
    public CommonResult<PageResult<ProjectProcessHandoverRespVO>> getManagementPage(
            @Valid ProjectProcessHandoverPageReqVO reqVO) {
        PageResult<ProjectProcessHandoverReviewDO> result = projectProcessHandoverService.getManagementPage(reqVO);
        return success(new PageResult<>(responseAssembler.assemble(result.getList()), result.getTotal()));
    }

    @GetMapping("/management-get")
    @Operation(summary = "按数据权限查询工序交接管理详情")
    @PreAuthorize("@ss.hasPermission('project:process-handover:query')")
    public CommonResult<ProjectProcessHandoverRespVO> getManagementReview(@RequestParam("id") Long id) {
        return success(responseAssembler.assemble(Collections.singletonList(
                projectProcessHandoverService.getManagementReview(id))).get(0));
    }

    @GetMapping("/get")
    @Operation(summary = "Get project process handover review")
    @Parameter(name = "id", description = "Handover review ID", required = true, example = "1024")
    public CommonResult<ProjectProcessHandoverRespVO> get(@RequestParam("id") Long id) {
        ProjectProcessHandoverReviewDO review =
                projectProcessHandoverService.getHandoverReview(id, getLoginUserId());
        return success(responseAssembler.assemble(Collections.singletonList(review)).get(0));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project process handover review page")
    public CommonResult<PageResult<ProjectProcessHandoverRespVO>> getPage(
            @Valid ProjectProcessHandoverPageReqVO pageReqVO) {
        PageResult<ProjectProcessHandoverReviewDO> pageResult =
                projectProcessHandoverService.getHandoverReviewPage(getLoginUserId(), pageReqVO);
        return success(new PageResult<>(responseAssembler.assemble(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/approve")
    @Operation(summary = "Approve project process handover")
    @PreAuthorize("@ss.hasPermission('project:process-handover:update')")
    public CommonResult<Boolean> approve(@Valid @RequestBody ProjectProcessHandoverReviewReqVO reqVO) {
        projectProcessHandoverService.approve(reqVO.getId(), getLoginUserId(), reqVO.getRemark());
        return success(true);
    }

    @PostMapping("/reject")
    @Operation(summary = "Reject project process handover")
    @PreAuthorize("@ss.hasPermission('project:process-handover:update')")
    public CommonResult<Boolean> reject(@Valid @RequestBody ProjectProcessHandoverReviewReqVO reqVO) {
        projectProcessHandoverService.reject(reqVO.getId(), getLoginUserId(), reqVO.getReason());
        return success(true);
    }

}
