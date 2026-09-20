package cn.iocoder.yudao.module.project.controller.admin.approval;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskRejectReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskDetailRespVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterService;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalResponseNameAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project approval center")
@RestController
@RequestMapping("/project/approval/task")
@Validated
public class ProjectApprovalCenterController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectApprovalCenterService projectApprovalCenterService;

    @Resource
    private ProjectApprovalResponseNameAssembler approvalNameAssembler;

    @GetMapping("/todo-page")
    @Operation(summary = "Get project approval todo task page")
    public CommonResult<PageResult<ProjectApprovalTaskRespVO>> getTodoTaskPage(
            @Valid ProjectApprovalTaskPageReqVO pageReqVO) {
        return success(approvalNameAssembler.fill(projectNameAssembler.fill(
                projectApprovalCenterService.getTodoTaskPage(getLoginUserId(), pageReqVO))));
    }

    @GetMapping("/done-page")
    @Operation(summary = "Get project approval done task page")
    public CommonResult<PageResult<ProjectApprovalTaskRespVO>> getDoneTaskPage(
            @Valid ProjectApprovalTaskPageReqVO pageReqVO) {
        return success(approvalNameAssembler.fill(projectNameAssembler.fill(
                projectApprovalCenterService.getDoneTaskPage(getLoginUserId(), pageReqVO))));
    }

    @GetMapping("/detail")
    @Operation(summary = "Get project approval task detail")
    @Parameter(name = "processInstanceId", description = "BPM process instance ID", required = true)
    @Parameter(name = "taskId", description = "BPM task ID")
    public CommonResult<ProjectApprovalTaskDetailRespVO> getTaskDetail(
            @RequestParam("processInstanceId") String processInstanceId,
            @RequestParam(value = "taskId", required = false) String taskId) {
        ProjectApprovalTaskDetailRespVO detail = projectApprovalCenterService.getTaskDetail(
                getLoginUserId(), processInstanceId, taskId);
        if (detail != null) {
            projectNameAssembler.fill(detail.getApplication());
            approvalNameAssembler.fill(detail.getApplication());
            projectNameAssembler.fill(detail.getVersionChain());
        }
        return success(detail);
    }

    @PutMapping("/approve")
    @Operation(summary = "Approve project approval task")
    @PreAuthorize("@ss.hasPermission('project:approval:update')")
    public CommonResult<Boolean> approveTask(@Valid @RequestBody BpmTaskApproveReqVO reqVO) {
        projectApprovalCenterService.approveTask(getLoginUserId(), reqVO);
        return success(true);
    }

    @PutMapping("/reject")
    @Operation(summary = "Reject project approval task")
    @PreAuthorize("@ss.hasPermission('project:approval:update')")
    public CommonResult<Boolean> rejectTask(@Valid @RequestBody BpmTaskRejectReqVO reqVO) {
        projectApprovalCenterService.rejectTask(getLoginUserId(), reqVO);
        return success(true);
    }

}
