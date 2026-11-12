package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseQueryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name="管理后台 - 月度费用")
@RestController
@RequestMapping("/project/monthly-expense")
@Validated
public class ProjectMonthlyExpenseController {
    @Resource private ProjectMonthlyExpenseService service;
    @Resource private ProjectMonthlyExpenseQueryService query;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:create')")
    public CommonResult<String> create(@RequestBody ProjectMonthlyExpenseCreateReqVO request) {
        return success(service.create(request,SecurityFrameworkUtils.getLoginUserId(),SecurityFrameworkUtils.getLoginUserDeptId()).toString());
    }
    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:update')")
    public CommonResult<Boolean> update(@RequestBody ProjectMonthlyExpenseUpdateReqVO request) {
        service.update(request,SecurityFrameworkUtils.getLoginUserId(),SecurityFrameworkUtils.getLoginUserDeptId());return success(true);
    }
    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:confirm')")
    public CommonResult<Boolean> confirm(@RequestBody ProjectMonthlyExpenseConfirmReqVO request) {
        service.confirm(request,SecurityFrameworkUtils.getLoginUserId(),SecurityFrameworkUtils.getLoginUserDeptId());return success(true);
    }
    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:query')")
    public CommonResult<ProjectMonthlyExpenseDetailRespVO> get(@RequestParam("id") Long id) {return success(query.get(id));}
    @GetMapping("/group-get")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:query')")
    public CommonResult<ProjectMonthlyExpenseDetailRespVO.MonthlyResult> getGroup(@RequestParam("groupId") Long groupId) {
        return success(query.getGroup(groupId));
    }
    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:query')")
    public CommonResult<PageResult<ProjectMonthlyExpenseRespVO>> page(@Valid ProjectMonthlyExpensePageReqVO request) {return success(query.page(request));}
    @GetMapping("/history-page")
    @PreAuthorize("@ss.hasPermission('project:monthly-expense:query')")
    public CommonResult<PageResult<ProjectMonthlyExpenseHistoryRespVO>> history(@RequestParam("groupId") Long groupId,@Valid PageParam page) {
        return success(query.history(groupId,page));
    }
}
