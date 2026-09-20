package cn.iocoder.yudao.module.project.controller.admin.report;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import cn.iocoder.yudao.module.project.service.report.ProjectReportDefService;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExcelWriter;
import cn.iocoder.yudao.module.project.service.report.ProjectReportQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import java.io.IOException;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "Admin - Project report")
@RestController
@RequestMapping("/project/report")
@Validated
public class ProjectReportController {

    @Resource
    private ProjectReportDefService projectReportDefService;
    @Resource
    private ProjectReportQueryService projectReportQueryService;
    @Resource
    private ProjectReportExcelWriter projectReportExcelWriter;

    @GetMapping("/def/page")
    @Operation(summary = "Get project report definition page")
    public CommonResult<PageResult<ProjectReportDefRespVO>> getReportDefPage(
            @Valid ProjectReportDefPageReqVO pageReqVO) {
        return success(projectReportDefService.getReportDefPage(pageReqVO));
    }

    @PostMapping("/def/create")
    @Operation(summary = "Create project report definition")
    @PreAuthorize("@ss.hasPermission('project:report-def:create')")
    public CommonResult<Long> createReportDef(@Valid @RequestBody ProjectReportDefSaveReqVO createReqVO) {
        return success(projectReportDefService.createReportDef(createReqVO));
    }

    @PutMapping("/def/update")
    @Operation(summary = "Update project report definition")
    @PreAuthorize("@ss.hasPermission('project:report-def:update')")
    public CommonResult<Boolean> updateReportDef(@Valid @RequestBody ProjectReportDefSaveReqVO updateReqVO) {
        projectReportDefService.updateReportDef(updateReqVO);
        return success(true);
    }

    @PostMapping("/query")
    @Operation(summary = "Query project report")
    public CommonResult<ProjectReportQueryRespVO> queryReport(@Valid @RequestBody ProjectReportQueryReqVO reqVO) {
        return success(projectReportQueryService.queryReport(reqVO));
    }

    @PostMapping("/export")
    @Operation(summary = "Export project report")
    @PreAuthorize("@ss.hasPermission('project:report:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void export(@Valid @RequestBody ProjectReportExportReqVO reqVO,
                       HttpServletResponse response) throws IOException {
        ProjectReportQueryRespVO result = projectReportQueryService.queryReport(reqVO.toQueryRequest());
        projectReportExcelWriter.write(response, result, reqVO);
    }

}
