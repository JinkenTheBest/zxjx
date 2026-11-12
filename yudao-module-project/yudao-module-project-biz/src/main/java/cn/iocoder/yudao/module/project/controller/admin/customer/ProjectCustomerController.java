package cn.iocoder.yudao.module.project.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.*;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerService;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerStatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.util.List;
import java.util.Collections;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 客户档案")
@RestController
@RequestMapping("/project/customer")
@Validated
public class ProjectCustomerController {
    @Resource
    private ProjectCustomerService customerService;
    @Resource
    private ProjectCustomerStatisticsService statisticsService;

    @PostMapping("/create")
    @Operation(summary = "新增客户")
    @PreAuthorize("@ss.hasPermission('project:customer:create')")
    public CommonResult<Long> createCustomer(@Valid @RequestBody ProjectCustomerSaveReqVO reqVO) {
        return success(customerService.createCustomer(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "编辑客户")
    @PreAuthorize("@ss.hasPermission('project:customer:update')")
    public CommonResult<Boolean> updateCustomer(
            @Validated(ProjectCustomerSaveReqVO.Update.class) @RequestBody ProjectCustomerSaveReqVO reqVO) {
        customerService.updateCustomer(reqVO);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得客户基本资料")
    @PreAuthorize("@ss.hasPermission('project:customer:query')")
    public CommonResult<ProjectCustomerRespVO> getCustomer(
            @RequestParam("id") @Positive(message = "客户查询失败：客户编号必须大于零") Long id) {
        ProjectCustomerRespVO response = BeanUtils.toBean(customerService.getCustomer(id), ProjectCustomerRespVO.class);
        statisticsService.fillStatistics(Collections.singletonList(response));
        return success(response);
    }

    @GetMapping("/page")
    @Operation(summary = "获得客户分页")
    @PreAuthorize("@ss.hasPermission('project:customer:query')")
    public CommonResult<PageResult<ProjectCustomerRespVO>> getCustomerPage(@Valid ProjectCustomerPageReqVO reqVO) {
        PageResult<ProjectCustomerRespVO> response = BeanUtils.toBean(customerService.getCustomerPage(reqVO), ProjectCustomerRespVO.class);
        statisticsService.fillStatistics(response.getList());
        return success(response);
    }

    @GetMapping("/project-page")
    @Operation(summary = "获得客户可见项目经营分页")
    @PreAuthorize("@ss.hasPermission('project:customer:query')")
    public CommonResult<PageResult<ProjectCustomerProjectRespVO>> getCustomerProjectPage(
            @Valid ProjectCustomerProjectPageReqVO reqVO) {
        return success(statisticsService.getProjectPage(reqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得客户选择简表")
    @PreAuthorize("@ss.hasAnyPermissions('project:customer:query', 'project:base:create', 'project:base:update', 'project:contract:query', 'project:contract:create', 'project:contract:update', 'project:product-outbound:create', 'project:product-outbound:update', 'project:delivery-signoff:create', 'project:delivery-signoff:update')")
    public CommonResult<List<ProjectCustomerSimpleRespVO>> getCustomerSimpleList() {
        return success(BeanUtils.toBean(customerService.getCustomerSimpleList(), ProjectCustomerSimpleRespVO.class));
    }
}
