package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverRespVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverReviewReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskFinishReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverResponseAssembler;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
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

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Mobile - Project process operations")
@RestController
@RequestMapping("/project/mobile")
@Validated
public class ProjectMobileProcessController {

    @Resource
    private ProjectProcessHandoverResponseAssembler responseAssembler;

    @Resource
    private ProjectProcessTaskService processTaskService;
    @Resource
    private ProjectProcessHandoverService handoverService;

    @PostMapping("/process-task/start")
    @Operation(summary = "Start or resume my process task")
    @Parameter(name = "id", description = "Process task ID", required = true, example = "1024")
    public CommonResult<Boolean> startProcessTask(@RequestParam("id") Long id) {
        processTaskService.startProcessTask(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/process-task/pause")
    @Operation(summary = "Pause my process task")
    @Parameter(name = "id", description = "Process task ID", required = true, example = "1024")
    public CommonResult<Boolean> pauseProcessTask(@RequestParam("id") Long id) {
        processTaskService.pauseProcessTask(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/process-task/finish")
    @Operation(summary = "Finish my process task and enter the deterministic next flow")
    public CommonResult<Boolean> finishProcessTask(@Valid @RequestBody ProjectProcessTaskFinishReqVO reqVO) {
        processTaskService.finishProcessTask(reqVO.getId(), getLoginUserId(), reqVO.getAttachmentUrls(),
                reqVO.getRemark());
        return success(true);
    }

    @GetMapping("/process-handover/get")
    @Operation(summary = "Get my process handover review")
    @Parameter(name = "id", description = "Handover review ID", required = true, example = "1024")
    public CommonResult<ProjectProcessHandoverRespVO> getHandoverReview(@RequestParam("id") Long id) {
        ProjectProcessHandoverReviewDO review = handoverService.getHandoverReview(id, getLoginUserId());
        return success(responseAssembler.assemble(Collections.singletonList(review)).get(0));
    }

    @GetMapping("/process-handover/page")
    @Operation(summary = "Get my process handover review page")
    public CommonResult<PageResult<ProjectProcessHandoverRespVO>> getHandoverReviewPage(
            @Valid ProjectProcessHandoverPageReqVO pageReqVO) {
        PageResult<ProjectProcessHandoverReviewDO> page =
                handoverService.getHandoverReviewPage(getLoginUserId(), pageReqVO);
        return success(new PageResult<>(responseAssembler.assemble(page.getList()), page.getTotal()));
    }

    @PostMapping("/process-handover/approve")
    @Operation(summary = "Approve the previous process handover assigned to me")
    public CommonResult<Boolean> approveHandover(@Valid @RequestBody ProjectProcessHandoverReviewReqVO reqVO) {
        handoverService.approve(reqVO.getId(), getLoginUserId(), reqVO.getRemark());
        return success(true);
    }

    @PostMapping("/process-handover/reject")
    @Operation(summary = "Reject the previous process handover assigned to me")
    public CommonResult<Boolean> rejectHandover(@Valid @RequestBody ProjectProcessHandoverReviewReqVO reqVO) {
        handoverService.reject(reqVO.getId(), getLoginUserId(), reqVO.getReason());
        return success(true);
    }

}
