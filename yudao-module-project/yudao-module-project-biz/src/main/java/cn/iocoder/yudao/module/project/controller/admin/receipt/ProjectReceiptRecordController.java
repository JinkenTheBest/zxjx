package cn.iocoder.yudao.module.project.controller.admin.receipt;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.service.receipt.ProjectReceiptRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project receipt record")
@RestController
@RequestMapping("/project/receipt-record")
@Validated
public class ProjectReceiptRecordController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.receipt.ProjectReceiptResponseAssembler projectNameAssembler;

    @Resource
    private ProjectReceiptRecordService projectReceiptRecordService;

    @PostMapping("/create")
    @Operation(summary = "Create project receipt record draft")
    @PreAuthorize("@ss.hasPermission('project:receipt-record:create')")
    public CommonResult<Long> createReceiptRecord(@Valid @RequestBody ProjectReceiptRecordSaveReqVO createReqVO) {
        return success(projectReceiptRecordService.createReceiptRecord(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project receipt record draft")
    @PreAuthorize("@ss.hasPermission('project:receipt-record:update')")
    public CommonResult<Boolean> updateReceiptRecord(@Valid @RequestBody ProjectReceiptRecordSaveReqVO updateReqVO) {
        projectReceiptRecordService.updateReceiptRecord(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project receipt record draft")
    @Parameter(name = "id", description = "Receipt record ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:receipt-record:delete')")
    public CommonResult<Boolean> deleteReceiptRecord(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectReceiptRecordService.deleteReceiptRecord(id, getLoginUserId(), reason);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认项目回款到账")
    @PreAuthorize("@ss.hasPermission('project:receipt-record:update')")
    public CommonResult<Boolean> confirmReceiptRecord(@RequestParam("id") Long id) {
        projectReceiptRecordService.confirmReceiptRecord(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project receipt record detail")
    @Parameter(name = "id", description = "Receipt record ID", required = true, example = "1024")
    public CommonResult<ProjectReceiptRecordRespVO> getReceiptRecord(@RequestParam("id") Long id) {
        ProjectReceiptRecordDO receiptRecord = projectReceiptRecordService.validateReceiptRecord(id);
        return success(projectNameAssembler.fill(BeanUtils.toBean(receiptRecord, ProjectReceiptRecordRespVO.class)));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project receipt record page")
    public CommonResult<PageResult<ProjectReceiptRecordRespVO>> getReceiptRecordPage(
            @Valid ProjectReceiptRecordPageReqVO pageReqVO) {
        PageResult<ProjectReceiptRecordDO> pageResult =
                projectReceiptRecordService.getReceiptRecordPage(pageReqVO);
        return success(projectNameAssembler.fill(BeanUtils.toBean(pageResult, ProjectReceiptRecordRespVO.class)));
    }

}
