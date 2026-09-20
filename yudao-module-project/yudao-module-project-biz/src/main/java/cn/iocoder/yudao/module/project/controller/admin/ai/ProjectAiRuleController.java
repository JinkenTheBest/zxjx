package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRulePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiRuleService;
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

@Tag(name = "Admin - Project AI rule")
@RestController
@RequestMapping("/project/ai/rule")
@Validated
public class ProjectAiRuleController {

    @Resource
    private ProjectAiRuleService projectAiRuleService;

    @PostMapping("/create")
    @Operation(summary = "Create AI rule definition")
    @PreAuthorize("@ss.hasPermission('project:ai-rule:create')")
    public CommonResult<Long> createRule(@Valid @RequestBody ProjectAiRuleSaveReqVO createReqVO) {
        return success(projectAiRuleService.createRule(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update AI rule definition")
    @PreAuthorize("@ss.hasPermission('project:ai-rule:update')")
    public CommonResult<Boolean> updateRule(@Valid @RequestBody ProjectAiRuleSaveReqVO updateReqVO) {
        projectAiRuleService.updateRule(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete AI rule definition")
    @Parameter(name = "id", description = "Rule ID", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('project:ai-rule:delete')")
    public CommonResult<Boolean> deleteRule(@RequestParam("id") Long id,
            @RequestParam("reason") String reason) {
        projectAiRuleService.deleteRule(id, getLoginUserId(), reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get AI rule definition")
    @Parameter(name = "id", description = "Rule ID", required = true, example = "1024")
    public CommonResult<ProjectAiRuleRespVO> getRule(@RequestParam("id") Long id) {
        ProjectAiRuleDefDO rule = projectAiRuleService.getRule(id);
        return success(BeanUtils.toBean(rule, ProjectAiRuleRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "Get AI rule definition page")
    public CommonResult<PageResult<ProjectAiRuleRespVO>> getRulePage(@Valid ProjectAiRulePageReqVO pageReqVO) {
        PageResult<ProjectAiRuleDefDO> pageResult = projectAiRuleService.getRulePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ProjectAiRuleRespVO.class));
    }

    @GetMapping("/enabled-list")
    @Operation(summary = "Get enabled AI rule definitions")
    public CommonResult<List<ProjectAiRuleRespVO>> getEnabledRuleList(@RequestParam("bizObject") String bizObject,
                                                                      @RequestParam("analysisType") String analysisType) {
        return success(BeanUtils.toBean(projectAiRuleService.getEnabledRules(bizObject, analysisType),
                ProjectAiRuleRespVO.class));
    }

}
