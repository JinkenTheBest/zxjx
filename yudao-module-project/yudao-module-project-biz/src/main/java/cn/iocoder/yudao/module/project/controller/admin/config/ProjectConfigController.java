package cn.iocoder.yudao.module.project.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormConfigRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListConfigRespVO;
import cn.iocoder.yudao.module.project.service.config.ProjectConfigReadService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - Project dynamic config")
@RestController
@RequestMapping("/project")
@Validated
public class ProjectConfigController {

    @Resource
    private ProjectConfigReadService projectConfigReadService;
    @Resource
    private PermissionApi permissionApi;

    @GetMapping("/form/get")
    @Operation(summary = "Get dynamic form config")
    @Parameter(name = "objectCode", description = "Business object code", required = true, example = "cost_apply")
    @Parameter(name = "scene", description = "Form scene", required = true, example = "create")
    public CommonResult<ProjectFormConfigRespVO> getFormConfig(@RequestParam("objectCode") String objectCode,
                                                               @RequestParam("scene") String scene) {
        Long loginUserId = getLoginUserId();
        return success(projectConfigReadService.getFormConfig(objectCode, scene, loginUserId,
                getRoleIds(loginUserId)));
    }

    @GetMapping("/list-view/get")
    @Operation(summary = "Get dynamic list view config")
    @Parameter(name = "objectCode", description = "Business object code", required = true, example = "cost_apply")
    @Parameter(name = "scene", description = "List scene", required = true, example = "list")
    public CommonResult<ProjectListConfigRespVO> getListConfig(@RequestParam("objectCode") String objectCode,
                                                               @RequestParam("scene") String scene) {
        Long loginUserId = getLoginUserId();
        return success(projectConfigReadService.getListConfig(objectCode, scene, loginUserId,
                getRoleIds(loginUserId)));
    }

    private Set<Long> getRoleIds(Long loginUserId) {
        if (loginUserId == null) {
            return Collections.emptySet();
        }
        Set<Long> roleIds = permissionApi.getUserRoleIdListByUserId(loginUserId);
        return roleIds == null ? Collections.emptySet() : roleIds;
    }

}
