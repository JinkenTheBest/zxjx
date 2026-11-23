package cn.iocoder.yudao.module.project.controller.admin.process;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskResponseAssembler;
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
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project process task")
@RestController
@RequestMapping("/project/process-task")
@Validated
public class ProjectProcessTaskController {

    @Resource
    private ProjectProcessTaskResponseAssembler responseAssembler;

    @Resource
    private ProjectProcessTaskService projectProcessTaskService;

    @PostMapping("/generate-from-template")
    @Operation(summary = "Generate project process tasks from template")
    @PreAuthorize("@ss.hasPermission('project:process-task:create')")
    public CommonResult<Boolean> generateFromTemplate(@RequestParam("projectId") Long projectId,
            @RequestParam("templateId") Long templateId) {
        projectProcessTaskService.generateFromTemplate(projectId, templateId, getLoginUserId());
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "Get project process task page")
    public CommonResult<PageResult<ProjectProcessTaskRespVO>> getProcessTaskPage(
            @Valid ProjectProcessTaskPageReqVO pageReqVO) {
        PageResult<ProjectProcessTaskDO> pageResult = projectProcessTaskService.getProcessTaskPage(pageReqVO);
        return success(new PageResult<>(responseAssembler.assemble(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "Get project process task detail")
    @Parameter(name = "id", description = "Process task ID", required = true, example = "1024")
    public CommonResult<ProjectProcessTaskRespVO> getProcessTask(@RequestParam("id") Long id) {
        ProjectProcessTaskDO processTask = projectProcessTaskService.getProcessTask(id);
        return success(responseAssembler.assemble(Collections.singletonList(processTask)).get(0));
    }

    @PostMapping("/assign")
    @Operation(summary = "Assign project process task")
    @PreAuthorize("@ss.hasPermission('project:process-task:update')")
    public CommonResult<Boolean> assignProcessTask(@RequestParam("id") Long id,
            @RequestParam("ownerDeptId") Long ownerDeptId,
            @RequestParam("ownerUserId") Long ownerUserId,
            @RequestParam(value = "reason", required = false) String reason,
            @RequestParam(value = "additionalLaborAmount", required = false) java.math.BigDecimal additionalLaborAmount,
            @RequestParam(value = "taxRate", required = false) java.math.BigDecimal taxRate,
            @RequestParam(value = "feeDate", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate feeDate,
            @RequestParam(value = "requestId", required = false) String requestId) {
        projectProcessTaskService.assignProcessTask(id, ownerDeptId, ownerUserId, getLoginUserId(), reason, additionalLaborAmount, taxRate, feeDate, requestId);
        return success(true);
    }

    @PostMapping("/supplement")
    @Operation(summary = "Supplement project process task assignment")
    @PreAuthorize("@ss.hasPermission('project:process-task:update')")
    public CommonResult<Boolean> supplementProcessTask(@RequestParam("id") Long id,
            @RequestParam("ownerDeptId") Long ownerDeptId,
            @RequestParam("ownerUserId") Long ownerUserId,
            @RequestParam(value = "reason", required = false) String reason,
            @RequestParam(value = "additionalLaborAmount", required = false) java.math.BigDecimal additionalLaborAmount,
            @RequestParam(value = "taxRate", required = false) java.math.BigDecimal taxRate,
            @RequestParam(value = "feeDate", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate feeDate,
            @RequestParam(value = "requestId", required = false) String requestId) {
        projectProcessTaskService.supplementProcessTask(id, ownerDeptId, ownerUserId, getLoginUserId(), reason, additionalLaborAmount, taxRate, feeDate, requestId);
        return success(true);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "Withdraw project process task assignment")
    @PreAuthorize("@ss.hasPermission('project:process-task:update')")
    public CommonResult<Boolean> withdrawProcessTask(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectProcessTaskService.withdrawProcessTask(id, getLoginUserId(), reason);
        return success(true);
    }

    @PostMapping("/start")
    @Operation(summary = "Start project process task")
    @Parameter(name = "id", description = "Process task ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:process-task:update')")
    public CommonResult<Boolean> startProcessTask(@RequestParam("id") Long id) {
        projectProcessTaskService.startProcessTask(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/pause")
    @Operation(summary = "Pause project process task")
    @Parameter(name = "id", description = "Process task ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:process-task:update')")
    public CommonResult<Boolean> pauseProcessTask(@RequestParam("id") Long id) {
        projectProcessTaskService.pauseProcessTask(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/finish")
    @Operation(summary = "Finish project process task")
    @PreAuthorize("@ss.hasPermission('project:process-task:update')")
    public CommonResult<Boolean> finishProcessTask(@Valid @RequestBody ProjectProcessTaskFinishReqVO reqVO) {
        projectProcessTaskService.finishProcessTask(reqVO.getId(), getLoginUserId(), reqVO.getAttachmentUrls(),
                reqVO.getRemark());
        return success(true);
    }

}
