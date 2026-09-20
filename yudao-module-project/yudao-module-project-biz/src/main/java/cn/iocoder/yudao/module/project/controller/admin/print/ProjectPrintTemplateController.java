package cn.iocoder.yudao.module.project.controller.admin.print;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintPreviewRespVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateRespVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintRenderService;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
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

@Tag(name = "Admin - Project print template")
@RestController
@RequestMapping("/project/print-template")
@Validated
public class ProjectPrintTemplateController {

    @Resource
    private ProjectPrintTemplateService projectPrintTemplateService;
    @Resource
    private ProjectPrintRenderService projectPrintRenderService;

    @PostMapping("/create")
    @Operation(summary = "Create project print template")
    @PreAuthorize("@ss.hasPermission('project:print-template:create')")
    public CommonResult<Long> createTemplate(@Valid @RequestBody ProjectPrintTemplateSaveReqVO reqVO) {
        return success(projectPrintTemplateService.createTemplate(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project print template")
    @PreAuthorize("@ss.hasPermission('project:print-template:update')")
    public CommonResult<Boolean> updateTemplate(@Valid @RequestBody ProjectPrintTemplateSaveReqVO reqVO) {
        projectPrintTemplateService.updateTemplate(reqVO);
        return success(true);
    }

    @PutMapping("/enable")
    @Operation(summary = "Enable project print template version")
    @Parameter(name = "id", description = "Print template ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:print-template:update')")
    public CommonResult<Boolean> enableVersion(@RequestParam("id") Long id,
            @RequestParam(value = "remark", required = false) String remark) {
        projectPrintTemplateService.enableVersion(id, getLoginUserId(), remark);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project print template")
    @Parameter(name = "id", description = "Print template ID", required = true, example = "1024")
    public CommonResult<ProjectPrintTemplateRespVO> getTemplate(@RequestParam("id") Long id) {
        ProjectPrintTemplateDO template = projectPrintTemplateService.getTemplate(id);
        return success(BeanUtils.toBean(template, ProjectPrintTemplateRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project print template page")
    public CommonResult<PageResult<ProjectPrintTemplateRespVO>> getTemplatePage(
            @Valid ProjectPrintTemplatePageReqVO reqVO) {
        PageResult<ProjectPrintTemplateDO> pageResult = projectPrintTemplateService.getTemplatePage(reqVO);
        return success(BeanUtils.toBean(pageResult, ProjectPrintTemplateRespVO.class));
    }

    @GetMapping("/preview")
    @Operation(summary = "Preview project print template")
    public CommonResult<ProjectPrintPreviewRespVO> preview(
            @RequestParam("objectCode") String objectCode, @RequestParam("bizId") Long bizId) {
        return success(projectPrintRenderService.preview(objectCode, bizId));
    }

}
