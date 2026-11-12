package cn.iocoder.yudao.module.project.controller.admin.companycost;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;
import cn.iocoder.yudao.module.project.service.companycost.ProjectCompanyCostService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 公司成本")
@RestController
@RequestMapping("/project/company-cost")
@Validated
public class ProjectCompanyCostController {
    @Resource private ProjectCompanyCostService service;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('project:company-cost:create')")
    public CommonResult<Long> create(@RequestBody ProjectCompanyCostCreateReqVO req) {
        return success(service.create(req, SecurityFrameworkUtils.getLoginUserId(), SecurityFrameworkUtils.getLoginUserDeptId()));
    }
    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('project:company-cost:query')")
    public CommonResult<ProjectCompanyCostRespVO> get(@RequestParam("id") Long id) { return success(service.get(id)); }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:company-cost:query')")
    public CommonResult<PageResult<ProjectCompanyCostRespVO>> page(@Valid ProjectCompanyCostPageReqVO req) { return success(service.page(req)); }

    @GetMapping("/summary")
    @PreAuthorize("@ss.hasPermission('project:company-cost:query')")
    public CommonResult<ProjectCompanyCostSummaryRespVO> summary(@Valid ProjectCompanyCostPageReqVO req) { return success(service.summary(req)); }
}
