package cn.iocoder.yudao.module.project.service.ai.credential;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiQwenCredentialDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiQwenCredentialMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

/**
 * Tenant-scoped resolver for the configured Qwen API key.
 */
@Service
public class ProjectQwenCredentialAccessorImpl implements ProjectQwenCredentialAccessor {

    @Resource
    private ProjectAiQwenCredentialMapper credentialMapper;
    @Override
    public char[] getCurrentCredential() {
        ProjectAiQwenCredentialDO credential = currentConfiguration();
        if (credential.getApiKey() == null || credential.getApiKey().trim().isEmpty()) {
            throw new IllegalStateException("Qwen credential is not configured for the current tenant");
        }
        return credential.getApiKey().toCharArray();
    }

    @Override
    public String getCurrentApiHost() {
        return currentConfiguration().getApiHost();
    }

    private ProjectAiQwenCredentialDO currentConfiguration() {
        ProjectAiQwenCredentialDO credential = credentialMapper.selectByTenantId(
                TenantContextHolder.getRequiredTenantId());
        if (credential == null) {
            throw new IllegalStateException("Qwen credential is not configured for the current tenant");
        }
        return credential;
    }

    @Override
    public String getCurrentChatModel(String fallback) {
        String model = currentConfiguration().getChatModel();
        return model == null || model.trim().isEmpty() ? fallback : model.trim();
    }

    @Override
    public String getCurrentEmbeddingModel(String fallback) {
        String model = currentConfiguration().getEmbeddingModel();
        return model == null || model.trim().isEmpty() ? fallback : model.trim();
    }

}
