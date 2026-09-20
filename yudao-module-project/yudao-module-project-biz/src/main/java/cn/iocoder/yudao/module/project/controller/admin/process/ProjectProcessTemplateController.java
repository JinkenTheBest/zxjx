package cn.iocoder.yudao.module.project.controller.admin.process;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateRespVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTemplateService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTemplateResponseAssembler;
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
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project process template")
@RestController
@RequestMapping("/project/process-template")
@Validated
public class ProjectProcessTemplateController {

    @Resource
    private ProjectProcessTemplateService projectProcessTemplateService;

    @Resource
    private ProjectProcessTemplateResponseAssembler responseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create project process template")
    @PreAuthorize("@ss.hasPermission('project:process-template:create')")
    public CommonResult<Long> createProcessTemplate(
            @Valid @RequestBody ProjectProcessTemplateSaveReqVO createReqVO) {
        return success(projectProcessTemplateService.createProcessTemplate(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update project process template")
    @PreAuthorize("@ss.hasPermission('project:process-template:update')")
    public CommonResult<Boolean> updateProcessTemplate(
            @Valid @RequestBody ProjectProcessTemplateSaveReqVO updateReqVO) {
        projectProcessTemplateService.updateProcessTemplate(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete project process template")
    @Parameter(name = "id", description = "Process template ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:process-template:delete')")
    public CommonResult<Boolean> deleteProcessTemplate(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectProcessTemplateService.deleteProcessTemplate(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get project process template detail")
    @Parameter(name = "id", description = "Process template ID", required = true, example = "1024")
    public CommonResult<ProjectProcessTemplateRespVO> getProcessTemplate(@RequestParam("id") Long id) {
        ProjectProcessTemplateDO template = projectProcessTemplateService.validateProcessTemplate(id);
        List<ProjectProcessTemplateItemDO> items = projectProcessTemplateService.getProcessTemplateItemList(id);
        ProjectProcessTemplateRespVO respVO = BeanUtils.toBean(template, ProjectProcessTemplateRespVO.class);
        respVO.setItems(BeanUtils.toBean(items, ProjectProcessTemplateRespVO.Item.class));
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "Get project process template page")
    public CommonResult<PageResult<ProjectProcessTemplateRespVO>> getProcessTemplatePage(
            @Valid ProjectProcessTemplatePageReqVO pageReqVO) {
        PageResult<ProjectProcessTemplateDO> pageResult =
                projectProcessTemplateService.getProcessTemplatePage(pageReqVO);
        return success(responseAssembler.assemble(pageResult));
    }

}
