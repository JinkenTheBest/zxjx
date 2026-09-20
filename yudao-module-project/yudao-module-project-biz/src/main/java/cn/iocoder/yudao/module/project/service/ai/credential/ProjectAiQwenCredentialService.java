package cn.iocoder.yudao.module.project.service.ai.credential;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRespVO;

public interface ProjectAiQwenCredentialService {

    ProjectAiQwenCredentialRespVO getCredential();

    ProjectAiQwenCredentialRespVO saveConfiguration(String apiKey, String apiHost, String chatModel, String embeddingModel);
}
