package cn.iocoder.yudao.module.project.service.ai.credential;

/**
 * Resolves the current tenant's enabled Qwen credential for one request.
 */
@FunctionalInterface
public interface ProjectQwenCredentialAccessor {

    /**
     * Returns a caller-owned credential buffer. The caller must clear it after use.
     */
    char[] getCurrentCredential();

    /**
     * Returns the current tenant's OpenAI-compatible Qwen API Host.
     */
    default String getCurrentApiHost() {
        return null;
    }

    default String getCurrentChatModel(String fallback) {
        return fallback;
    }

    default String getCurrentEmbeddingModel(String fallback) {
        return fallback;
    }

}
