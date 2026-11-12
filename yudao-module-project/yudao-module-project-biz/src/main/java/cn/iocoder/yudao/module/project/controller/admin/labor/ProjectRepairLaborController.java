package cn.iocoder.yudao.module.project.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.*;
import cn.iocoder.yudao.module.project.service.labor.ProjectRepairLaborService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.Positive;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 维修普通工费")
@RestController
@RequestMapping("/project/repair-labor")
@Validated
public class ProjectRepairLaborController {
    @Resource private ProjectRepairLaborService repairLaborService;

    @PostMapping("/create")
    @Operation(summary = "新增维修普通工费")
    @PreAuthorize("@ss.hasPermission('project:repair-labor:create')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectRepairLaborCreateReqVO req) {
        return success(repairLaborService.createLabor(req, SecurityFrameworkUtils.getLoginUserId(),
                SecurityFrameworkUtils.getLoginUserDeptId()));
    }

    @GetMapping("/summary")
    @Operation(summary = "查询可见维修项目普通工费累计和锁定状态")
    public CommonResult<ProjectRepairLaborSummaryRespVO> summary(
            @RequestParam("projectId") @Positive(message = "维修普通工费查询失败：项目编号必须大于零") Long projectId) {
        return success(repairLaborService.getSummary(projectId));
    }

    @GetMapping("/page")
    @Operation(summary = "查询可见维修项目普通工费记录")
    public CommonResult<PageResult<ProjectRepairLaborRespVO>> page(@Valid ProjectRepairLaborPageReqVO req) {
        return success(repairLaborService.getPage(req));
    }
}
