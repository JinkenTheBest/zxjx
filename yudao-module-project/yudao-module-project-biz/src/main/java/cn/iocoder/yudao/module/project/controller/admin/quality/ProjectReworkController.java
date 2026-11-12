package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkCostRevisionReqVO;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkCostRevisionService;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkService;
import cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborService;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborRespVO;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project rework")
@RestController
@RequestMapping("/project/rework-record")
@Validated
public class ProjectReworkController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectReworkService projectReworkService;

    @Resource
    private ProjectQualityResponseAssembler qualityResponseAssembler;

    @Resource
    private ProjectReworkCostRevisionService costRevisionService;

    @Resource
    private ProjectReworkLaborService laborService;

    @GetMapping("/labor/page")
    @Operation(summary = "查询返工逐月实际工费")
    public CommonResult<PageResult<ProjectReworkLaborRespVO>> getLaborPage(@Valid ProjectReworkLaborPageReqVO request) {
        return success(laborService.getPage(request));
    }

    @PostMapping("/labor/create")
    @Operation(summary = "逐月上报返工实际工费")
    @PreAuthorize("@ss.hasPermission('project:rework-record:update')")
    public CommonResult<Long> createLabor(@RequestParam("id") Long id,
            @Valid @RequestBody ProjectReworkLaborCreateReqVO request) {
        return success(laborService.createLabor(id, getLoginUserId(), request));
    }

    @PostMapping("/labor/revise")
    @Operation(summary = "更正返工逐月实际工费")
    @PreAuthorize("@ss.hasPermission('project:rework-record:update')")
    public CommonResult<Boolean> reviseLabor(@RequestParam("id") Long id,
            @Valid @RequestBody ProjectReworkCostRevisionReqVO request) {
        laborService.reviseLabor(id, getLoginUserId(), request);
        return success(true);
    }

    @PostMapping("/revise-cost")
    @Operation(summary = "更正返工工费")
    @PreAuthorize("@ss.hasPermission('project:rework-record:update')")
    public CommonResult<Boolean> reviseCost(@RequestParam("id") Long id,
            @Valid @RequestBody ProjectReworkCostRevisionReqVO reqVO) {
        costRevisionService.reviseCost(id, getLoginUserId(), reqVO);
        return success(true);
    }

    @PostMapping("/finish")
    @Operation(summary = "Finish project rework")
    @Parameter(name = "id", description = "Rework record ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:rework-record:update')")
    public CommonResult<Boolean> finishRework(@RequestParam("id") Long id,
            @Valid @RequestBody ProjectReworkFinishReqVO reqVO) {
        projectReworkService.finishRework(id, getLoginUserId(), reqVO);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project rework record")
    @Parameter(name = "id", description = "Rework record ID", required = true, example = "1024")
    public CommonResult<ProjectReworkRespVO> getReworkRecord(@RequestParam("id") Long id) {
        ProjectReworkRecordDO record = projectReworkService.validateReworkRecord(id);
        ProjectReworkRespVO response = projectNameAssembler.fill(
                BeanUtils.toBean(record, ProjectReworkRespVO.class));
        return success(qualityResponseAssembler.fillRework(response));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project rework record page")
    public CommonResult<PageResult<ProjectReworkRespVO>> getReworkRecordPage(
            @Valid ProjectReworkPageReqVO pageReqVO) {
        PageResult<ProjectReworkRecordDO> pageResult = projectReworkService.getReworkRecordPage(pageReqVO);
        PageResult<ProjectReworkRespVO> response = projectNameAssembler.fill(
                BeanUtils.toBean(pageResult, ProjectReworkRespVO.class));
        return success(qualityResponseAssembler.fillRework(response));
    }

}
