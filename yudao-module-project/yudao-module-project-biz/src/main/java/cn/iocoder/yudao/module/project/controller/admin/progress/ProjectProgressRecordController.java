package cn.iocoder.yudao.module.project.controller.admin.progress;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO;
import cn.iocoder.yudao.module.project.service.progress.ProjectProgressRecordService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "Admin - Project progress record")
@RestController
@RequestMapping("/project/progress-record")
@Validated
public class ProjectProgressRecordController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectProgressRecordService projectProgressRecordService;

    @PostMapping("/create")
    @Operation(summary = "Create project progress record")
    @PreAuthorize("@ss.hasPermission('project:progress-record:create')")
    public CommonResult<Long> createProgressRecord(
            @Valid @RequestBody ProjectProgressRecordSaveReqVO createReqVO) {
        return success(projectProgressRecordService.createProgressRecord(createReqVO));
    }

    @GetMapping("/timeline")
    @Operation(summary = "Get project progress timeline")
    @Parameter(name = "projectId", description = "Project ID", required = true, example = "1024")
    public CommonResult<List<ProjectProgressRecordRespVO>> getProgressTimeline(
            @RequestParam("projectId") Long projectId) {
        List<ProjectProgressRecordDO> timeline = projectProgressRecordService.getProgressTimeline(projectId);
        return success(projectNameAssembler.fill(BeanUtils.toBean(timeline, ProjectProgressRecordRespVO.class)));
    }

}
