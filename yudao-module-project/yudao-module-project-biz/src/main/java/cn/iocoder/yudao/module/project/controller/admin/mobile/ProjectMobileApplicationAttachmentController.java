package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationAttachmentReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationWithAttachmentsReqVO;
import cn.iocoder.yudao.module.project.service.attachment.ProjectMobileApplicationAttachmentService;
import cn.iocoder.yudao.module.project.service.attachment.ProjectMobileApplicationCreateService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;

@RestController
@RequestMapping("/project/mobile/application-attachment")
@Validated
public class ProjectMobileApplicationAttachmentController {
    @Resource
    private ProjectMobileApplicationAttachmentService service;
    @Resource
    private ProjectMobileApplicationCreateService createService;

    @PostMapping("/create-cost")
    public CommonResult<Long> createCost(@Valid @RequestBody ProjectMobileApplicationWithAttachmentsReqVO.Cost request) {
        return success(createService.createCost(request, getLoginUserId(), getLoginUserDeptId()));
    }

    @PostMapping("/create-material")
    public CommonResult<Long> createMaterial(@Valid @RequestBody ProjectMobileApplicationWithAttachmentsReqVO.Material request) {
        return success(createService.createMaterial(request, getLoginUserId(), getLoginUserDeptId()));
    }

    @GetMapping("/list")
    public CommonResult<List<ProjectAttachmentRecordRespVO>> list(@RequestParam String objectCode,
            @RequestParam Long bizId) {
        return success(BeanUtils.toBean(service.list(objectCode, bizId, getLoginUserId()),
                ProjectAttachmentRecordRespVO.class));
    }

    @PostMapping("/create")
    public CommonResult<Long> create(@Valid @RequestBody ProjectMobileApplicationAttachmentReqVO request) {
        return success(service.create(request, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    public CommonResult<Boolean> delete(@RequestParam Long id) {
        service.delete(id, getLoginUserId());
        return success(true);
    }
}
