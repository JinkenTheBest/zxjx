package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileWorkReportCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskResponseAssembler;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Mobile - Project reporting")
@RestController
@RequestMapping("/project/mobile")
@Validated
public class ProjectMobileReportController {

    private static final String WORK_REPORT_PHOTO_DIRECTORY = "project/work-report";

    @Resource
    private ProjectProcessTaskService projectProcessTaskService;
    @Resource
    private ProjectProcessTaskResponseAssembler processTaskResponseAssembler;
    @Resource
    private ProjectWorkReportService projectWorkReportService;
    @Resource
    private ProjectWorkReportResponseAssembler workReportResponseAssembler;
    @Resource
    private FileApi fileApi;

    @GetMapping("/process-task/page")
    @Operation(summary = "Get my process task page")
    public CommonResult<PageResult<ProjectProcessTaskRespVO>> getMyProcessTaskPage(
            @Valid ProjectProcessTaskPageReqVO pageReqVO) {
        PageResult<ProjectProcessTaskDO> pageResult = projectProcessTaskService.getMyProcessTaskPage(
                getLoginUserId(), pageReqVO);
        return success(new PageResult<>(processTaskResponseAssembler.assemble(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/process-task/get")
    @Operation(summary = "Get my process task")
    @Parameter(name = "id", description = "Process task ID", required = true, example = "1024")
    public CommonResult<ProjectProcessTaskRespVO> getMyProcessTask(@RequestParam("id") Long id) {
        ProjectProcessTaskDO processTask = projectProcessTaskService.getMyProcessTask(getLoginUserId(), id);
        return success(processTaskResponseAssembler.assemble(Collections.singletonList(processTask)).get(0));
    }

    @PostMapping("/work-report/create")
    @Operation(summary = "Create my work report")
    @PreAuthorize("@ss.hasPermission('project:work-report:create')")
    public CommonResult<Long> createMyWorkReport(@Valid @RequestBody ProjectMobileWorkReportCreateReqVO createReqVO) {
        Long loginUserId = getLoginUserId();
        Long loginDeptId = getLoginUserDeptId();
        ProjectWorkReportSaveReqVO saveReqVO = BeanUtils.toBean(createReqVO, ProjectWorkReportSaveReqVO.class);
        saveReqVO.setReportUserId(loginUserId);
        saveReqVO.setReportDeptId(loginDeptId);
        return success(projectWorkReportService.createMyWorkReport(loginUserId, loginDeptId, saveReqVO));
    }

    @GetMapping("/work-report/page")
    @Operation(summary = "Get my work report page")
    public CommonResult<PageResult<ProjectWorkReportRespVO>> getMyWorkReportPage(
            @Valid ProjectWorkReportPageReqVO pageReqVO) {
        PageResult<ProjectWorkReportDO> pageResult = projectWorkReportService.getMyWorkReportPage(getLoginUserId(),
                pageReqVO);
        return success(new PageResult<>(workReportResponseAssembler.assemble(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/work-report/get")
    @Operation(summary = "Get my work report")
    @Parameter(name = "id", description = "Work report ID", required = true, example = "1024")
    public CommonResult<ProjectWorkReportRespVO> getMyWorkReport(@RequestParam("id") Long id) {
        ProjectWorkReportDO workReport = projectWorkReportService.getMyWorkReport(getLoginUserId(), id);
        return success(workReportResponseAssembler.assemble(Collections.singletonList(workReport)).get(0));
    }

    @PostMapping("/work-report/photo/upload")
    @Operation(summary = "Upload work report photo")
    @Parameter(name = "file", description = "Work report photo", required = true)
    public CommonResult<String> uploadWorkReportPhoto(@RequestParam("file") MultipartFile file) throws Exception {
        return success(fileApi.createFile(file.getBytes(), file.getOriginalFilename(),
                WORK_REPORT_PHOTO_DIRECTORY, file.getContentType()));
    }

}
