package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationProcessReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceReinspectionOptionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkService;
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
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 项目验收申请")
@RestController
@RequestMapping("/project/acceptance-application")
@Validated
public class ProjectAcceptanceApplicationController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectAcceptanceApplicationService applicationService;

    @Resource
    private ProjectQualityResponseAssembler qualityResponseAssembler;

    @Resource
    private ProjectReworkService reworkService;

    @Resource
    private cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceService acceptanceService;

    @Resource
    private cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationCapacityService capacityService;

    @GetMapping("/capacity")
    @Operation(summary = "查询项目验收申请占量和剩余数量")
    @PreAuthorize("@ss.hasAnyPermissions('project:acceptance-application:create', 'project:acceptance-application:query')")
    public CommonResult<cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCapacityRespVO> capacity(
            @RequestParam("projectId") Long projectId) {
        return success(capacityService.getCapacity(projectId));
    }

    @PostMapping("/create")
    @Operation(summary = "创建并提交验收申请")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:create')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectAcceptanceApplicationCreateReqVO reqVO) {
        return success(applicationService.createApplication(getLoginUserId(), reqVO));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交验收申请")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:create')")
    public CommonResult<Boolean> submit(@Valid @RequestBody ProjectAcceptanceApplicationSubmitReqVO reqVO) {
        applicationService.submitApplication(getLoginUserId(), reqVO.getId());
        return success(true);
    }

    @PostMapping("/process")
    @Operation(summary = "处理验收申请")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:process')")
    public CommonResult<Boolean> process(@Valid @RequestBody ProjectAcceptanceApplicationProcessReqVO reqVO) {
        applicationService.processApplication(getLoginUserId(), reqVO);
        return success(true);
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:query')")
    @Operation(summary = "获得验收申请")
    @Parameter(name = "id", description = "验收申请 ID", required = true, example = "1024")
    public CommonResult<ProjectAcceptanceApplicationRespVO> get(@RequestParam("id") Long id) {
        return success(assembleApplication(id));
    }

    @GetMapping("/h5-get")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:h5-query')")
    @Operation(summary = "H5 获得验收申请")
    public CommonResult<ProjectAcceptanceApplicationRespVO> h5Get(@RequestParam("id") Long id) {
        return success(assembleApplication(id));
    }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:query')")
    @Operation(summary = "获得验收申请分页")
    public CommonResult<PageResult<ProjectAcceptanceApplicationRespVO>> page(
            @Valid ProjectAcceptanceApplicationPageReqVO pageReqVO) {
        return success(assembleApplicationPage(applicationService.getApplicationPage(pageReqVO)));
    }

    @GetMapping("/h5-page")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:h5-query')")
    @Operation(summary = "H5 获得验收申请分页")
    public CommonResult<PageResult<ProjectAcceptanceApplicationRespVO>> h5Page(
            @Valid ProjectAcceptanceApplicationPageReqVO pageReqVO) {
        return success(assembleApplicationPage(applicationService.getApplicationPage(pageReqVO)));
    }

    @GetMapping("/my-page")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:query')")
    @Operation(summary = "获得本人验收申请分页")
    public CommonResult<PageResult<ProjectAcceptanceApplicationRespVO>> myPage(
            @Valid ProjectAcceptanceApplicationPageReqVO pageReqVO) {
        return success(assembleApplicationPage(applicationService.getMyApplicationPage(pageReqVO)));
    }

    @GetMapping("/reinspection-option-list")
    @Operation(summary = "获得项目待复验候选项")
    @PreAuthorize("@ss.hasPermission('project:acceptance-application:create')")
    public CommonResult<List<ProjectAcceptanceReinspectionOptionRespVO>> getReinspectionOptionList(
            @RequestParam("projectId") Long projectId) {
        List<ProjectReworkRecordDO> records = reworkService.getPendingReinspectionOptions(projectId);
        List<ProjectAcceptanceReinspectionOptionRespVO> responses = records.stream().map(record -> {
            ProjectAcceptanceReinspectionOptionRespVO response =
                    BeanUtils.toBean(record, ProjectAcceptanceReinspectionOptionRespVO.class);
            response.setReworkId(record.getId());
            response.setReworkQty(acceptanceService.validateAcceptanceRecord(record.getAcceptanceId()).getUnqualifiedQty());
            response.setSourceAcceptanceId(record.getAcceptanceId());
            return response;
        }).collect(Collectors.toList());
        projectNameAssembler.fill(responses);
        qualityResponseAssembler.fillReinspectionOptions(responses);
        return success(responses);
    }

    private ProjectAcceptanceApplicationRespVO assembleApplication(Long id) {
        return projectNameAssembler.fill(qualityResponseAssembler.fillApplication(
                BeanUtils.toBean(applicationService.validateApplication(id), ProjectAcceptanceApplicationRespVO.class)));
    }

    private PageResult<ProjectAcceptanceApplicationRespVO> assembleApplicationPage(
            PageResult<ProjectAcceptanceApplicationDO> applications) {
        return projectNameAssembler.fill(qualityResponseAssembler.fillApplication(
                BeanUtils.toBean(applications, ProjectAcceptanceApplicationRespVO.class)));
    }

}
