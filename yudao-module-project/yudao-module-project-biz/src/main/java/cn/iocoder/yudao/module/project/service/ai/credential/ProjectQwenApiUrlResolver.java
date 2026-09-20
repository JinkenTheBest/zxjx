package cn.iocoder.yudao.module.project.service.ai.credential;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Validates a tenant Qwen API host and derives the OpenAI-compatible endpoints.
 */
public final class ProjectQwenApiUrlResolver {

    public static final String DEFAULT_API_HOST =
            "https://dashscope.aliyuncs.com/compatible-mode/v1";

    private ProjectQwenApiUrlResolver() {
    }

    public static String normalize(String apiHost) {
        String candidate = apiHost == null ? "" : apiHost.trim();
        if (candidate.isEmpty()) {
            throw new IllegalArgumentException("Qwen API Host 不能为空");
        }
        if (!candidate.contains("://")) {
            candidate = "https://" + candidate;
        }
        try {
            URI uri = new URI(candidate);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || uri.getPort() != -1
                    || !("aliyuncs.com".equalsIgnoreCase(host)
                    || host.toLowerCase().endsWith(".aliyuncs.com"))) {
                throw new IllegalArgumentException("Qwen API Host 必须是阿里云百炼提供的 HTTPS 地址");
            }
            String path = uri.getPath() == null ? "" : uri.getPath();
            path = path.replaceAll("/+$", "");
            if (path.endsWith("/chat/completions")) {
                path = path.substring(0, path.length() - "/chat/completions".length());
            } else if (path.endsWith("/embeddings")) {
                path = path.substring(0, path.length() - "/embeddings".length());
            }
            if (path.isEmpty()) {
                path = "/compatible-mode/v1";
            }
            if (!path.endsWith("/compatible-mode/v1")) {
                throw new IllegalArgumentException("Qwen API Host 必须指向 compatible-mode/v1");
            }
            return new URI("https", null, host.toLowerCase(), -1, path, null, null).toString();
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Qwen API Host 格式不正确", ex);
        }
    }

    public static String chatEndpoint(String apiHost, String fallbackEndpoint) {
        return endpoint(apiHost, fallbackEndpoint, "/chat/completions");
    }

    public static String embeddingEndpoint(String apiHost, String fallbackEndpoint) {
        return endpoint(apiHost, fallbackEndpoint, "/embeddings");
    }

    private static String endpoint(String apiHost, String fallbackEndpoint, String suffix) {
        if (apiHost == null || apiHost.trim().isEmpty()) {
            return fallbackEndpoint;
        }
        return normalize(apiHost) + suffix;
    }
}
