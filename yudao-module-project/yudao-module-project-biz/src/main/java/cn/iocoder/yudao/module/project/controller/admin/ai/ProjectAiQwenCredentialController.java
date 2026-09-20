package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialSaveReqVO;
import cn.iocoder.yudao.module.project.service.ai.credential.ProjectAiQwenCredentialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "Admin - Project Qwen credential")
@RestController
@RequestMapping("/project/ai/qwen-credential")
@Validated
public class ProjectAiQwenCredentialController {

    @Resource
    private ProjectAiQwenCredentialService credentialService;

    @GetMapping
    @ApiAccessLog(requestEnable = false, responseEnable = false)
    @Operation(summary = "Get tenant Qwen credential metadata")
    public CommonResult<ProjectAiQwenCredentialRespVO> getCredential() {
        return success(credentialService.getCredential());
    }

    @PutMapping("/save")
    @ApiAccessLog(requestEnable = false, responseEnable = false)
    @Operation(summary = "Save and validate tenant Qwen connection")
    @PreAuthorize("@ss.hasPermission('project:ai-credential:update')")
    public CommonResult<ProjectAiQwenCredentialRespVO> saveConfiguration(
            @Valid @RequestBody ProjectAiQwenCredentialSaveReqVO reqVO) {
        return success(credentialService.saveConfiguration(reqVO.getApiKey(), reqVO.getApiHost(),
                reqVO.getChatModel(), reqVO.getEmbeddingModel()));
    }
}
