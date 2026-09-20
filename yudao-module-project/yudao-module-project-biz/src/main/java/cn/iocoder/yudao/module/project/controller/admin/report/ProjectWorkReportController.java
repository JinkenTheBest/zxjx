package cn.iocoder.yudao.module.project.controller.admin.report;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportResponseAssembler;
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
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project work report")
@RestController
@RequestMapping("/project/work-report")
@Validated
public class ProjectWorkReportController {

    @Resource
    private ProjectWorkReportResponseAssembler responseAssembler;

    @Resource
    private ProjectWorkReportService projectWorkReportService;

    @PostMapping("/create")
    @Operation(summary = "Create project work report")
    @PreAuthorize("@ss.hasPermission('project:work-report:create')")
    public CommonResult<Long> createWorkReport(@Valid @RequestBody ProjectWorkReportSaveReqVO createReqVO) {
        return success(projectWorkReportService.createMyWorkReport(getLoginUserId(), getLoginUserDeptId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project work report")
    @PreAuthorize("@ss.hasPermission('project:work-report:update')")
    public CommonResult<Boolean> updateWorkReport(@Valid @RequestBody ProjectWorkReportSaveReqVO updateReqVO) {
        projectWorkReportService.updateMyWorkReport(getLoginUserId(), getLoginUserDeptId(), updateReqVO);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project work report detail")
    @Parameter(name = "id", description = "Work report ID", required = true, example = "1024")
    public CommonResult<ProjectWorkReportRespVO> getWorkReport(@RequestParam("id") Long id) {
        ProjectWorkReportDO workReport = projectWorkReportService.getWorkReport(id);
        return success(responseAssembler.assemble(Collections.singletonList(workReport)).get(0));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project work report page")
    public CommonResult<PageResult<ProjectWorkReportRespVO>> getWorkReportPage(
            @Valid ProjectWorkReportPageReqVO pageReqVO) {
        PageResult<ProjectWorkReportDO> pageResult = projectWorkReportService.getWorkReportPage(pageReqVO);
        return success(new PageResult<>(responseAssembler.assemble(pageResult.getList()), pageResult.getTotal()));
    }

}
