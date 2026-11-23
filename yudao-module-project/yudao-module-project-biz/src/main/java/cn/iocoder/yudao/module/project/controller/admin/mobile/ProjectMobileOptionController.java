package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileOptionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.service.project.ProjectOptionQuery;
import cn.iocoder.yudao.module.project.service.process.ProjectMyProcessProjectQuery;
import cn.iocoder.yudao.module.project.service.report.ProjectMyWorkReportProjectQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "移动端 - 项目选择")
@RestController
@RequestMapping("/project/mobile/project-option")
@Validated
public class ProjectMobileOptionController {

    @Resource
    private ProjectOptionQuery projectOptionQuery;

    @Resource
    private ProjectMyProcessProjectQuery myProcessProjectQuery;

    @Resource
    private ProjectMyWorkReportProjectQuery myWorkReportProjectQuery;
    @Resource
    private PermissionCommonApi permissionApi;

    @GetMapping("/my-report-page")
    @Operation(summary = "获得本人可见报工关联的项目选择项")
    public CommonResult<PageResult<ProjectMobileOptionRespVO>> getMyReportProjectOptionPage(
            @Valid ProjectBasePageReqVO pageReqVO) {
        PageResult<ProjectBaseDO> pageResult = myWorkReportProjectQuery.getProjectPage(getLoginUserId(), pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectMobileOptionRespVO.class));
    }

    @GetMapping("/my-process-page")
    @Operation(summary = "获得本人可见工序关联的项目选择项")
    public CommonResult<PageResult<ProjectMobileOptionRespVO>> getMyProcessProjectOptionPage(
            @Valid ProjectBasePageReqVO pageReqVO) {
        Long userId = getLoginUserId();
        PageResult<ProjectBaseDO> pageResult =
                permissionApi.hasAnyRoles(userId, "tenant_admin", "super_admin")
                        && permissionApi.hasAnyPermissions(userId, "project:work-report:query")
                        ? projectOptionQuery.getProjectPage(userId, pageReqVO)
                        : myProcessProjectQuery.getProjectPage(userId, pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectMobileOptionRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得当前租户的精简项目选择项")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<PageResult<ProjectMobileOptionRespVO>> getProjectOptionPage(
            @Valid ProjectBasePageReqVO pageReqVO) {
        PageResult<ProjectBaseDO> pageResult = projectOptionQuery.getProjectPage(getLoginUserId(), pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectMobileOptionRespVO.class));
    }

}
