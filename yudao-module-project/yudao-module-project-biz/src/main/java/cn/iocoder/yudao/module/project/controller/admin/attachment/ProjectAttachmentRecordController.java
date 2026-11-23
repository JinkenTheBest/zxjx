package cn.iocoder.yudao.module.project.controller.admin.attachment;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordSaveReqVO;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordResponseAssembler;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 项目业务附件关联")
@RestController
@RequestMapping("/project/attachment")
@Validated
public class ProjectAttachmentRecordController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectAttachmentRecordService service;
    @Resource
    private PermissionCommonApi permissionApi;

    @Resource
    private ProjectAttachmentRecordResponseAssembler responseAssembler;

    @PostMapping("/create")
    @Operation(summary = "创建业务附件关联")
    @PreAuthorize("@ss.hasPermission('project:attachment:create')")
    public CommonResult<Long> create(@Valid @RequestBody ProjectAttachmentRecordSaveReqVO reqVO) {
        return success(service.create(reqVO, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除业务附件关联")
    @Parameter(name = "reason", description = "删除原因", required = true)
    @PreAuthorize("@ss.hasPermission('project:attachment:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id,
            @RequestParam("reason") @NotBlank(message = "删除原因不能为空") String reason) {
        service.delete(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "获得业务附件关联列表")
    public CommonResult<List<ProjectAttachmentRecordRespVO>> list(
            @RequestParam("objectCode") String objectCode, @RequestParam("bizId") Long bizId) {
        Long userId = getLoginUserId();
        if (userId != null && permissionApi.hasAnyRoles(userId, "tenant_admin", "super_admin")) {
            return success(DataPermissionUtils.executeIgnore(() -> responseAssembler.fill(projectNameAssembler.fill(
                    BeanUtils.toBean(service.list(objectCode, bizId), ProjectAttachmentRecordRespVO.class)))));
        }
        return success(responseAssembler.fill(projectNameAssembler.fill(
                BeanUtils.toBean(service.list(objectCode, bizId), ProjectAttachmentRecordRespVO.class))));
    }

}
