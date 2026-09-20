package cn.iocoder.yudao.module.project.service.ai.credential;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiQwenCredentialDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiQwenCredentialMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import javax.annotation.Resource;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_CHAT_TEST_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_EMBEDDING_TEST_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.service.ai.vector.ProjectAiVectorServiceImpl.EMBEDDING_DIMENSION;

@Service
@Validated
@Slf4j
public class ProjectAiQwenCredentialServiceImpl implements ProjectAiQwenCredentialService {

    private static final String PROBE_TEXT = "qwen-connection-probe";
    private static final String DEFAULT_EMBEDDING_ENDPOINT =
            "https://dashscope.aliyuncs.com/compatible-mode/v1/embeddings";
    private static final String DEFAULT_EMBEDDING_MODEL = "text-embedding-v4";

    @Resource
    private ProjectAiQwenCredentialMapper credentialMapper;

    private final RestTemplate restTemplate;
    private final String embeddingEndpoint;
    private final String embeddingModel;
    private final String chatEndpoint;
    private final String chatModel;

    @Autowired
    public ProjectAiQwenCredentialServiceImpl(RestTemplateBuilder restTemplateBuilder,
            @Value("${yudao.project.ai.qwen.embedding-endpoint:" + DEFAULT_EMBEDDING_ENDPOINT + "}")
            String embeddingEndpoint,
            @Value("${yudao.project.ai.qwen.embedding-model:" + DEFAULT_EMBEDDING_MODEL + "}")
            String embeddingModel,
            @Value("${yudao.project.ai.qwen.chat-endpoint:https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions}")
            String chatEndpoint,
            @Value("${yudao.project.ai.qwen.chat-model:qwen3.7-plus}") String chatModel,
            @Value("${yudao.project.ai.qwen.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${yudao.project.ai.qwen.read-timeout-ms:30000}") long readTimeoutMs) {
        if (connectTimeoutMs < 1 || readTimeoutMs < 1) {
            throw new IllegalArgumentException("Qwen HTTP timeouts must be positive");
        }
        this.restTemplate = restTemplateBuilder
                .setConnectTimeout(Duration.ofMillis(connectTimeoutMs))
                .setReadTimeout(Duration.ofMillis(readTimeoutMs))
                .build();
        this.embeddingEndpoint = embeddingEndpoint;
        this.embeddingModel = embeddingModel;
        this.chatEndpoint = chatEndpoint;
        this.chatModel = chatModel;
    }

    ProjectAiQwenCredentialServiceImpl(ProjectAiQwenCredentialMapper credentialMapper,
            RestTemplate restTemplate, String embeddingEndpoint, String embeddingModel,
            String chatEndpoint, String chatModel) {
        this.credentialMapper = credentialMapper;
        this.restTemplate = restTemplate;
        this.embeddingEndpoint = embeddingEndpoint;
        this.embeddingModel = embeddingModel;
        this.chatEndpoint = chatEndpoint;
        this.chatModel = chatModel;
    }

    @Override
    public ProjectAiQwenCredentialRespVO getCredential() {
        ProjectAiQwenCredentialDO configuration = currentConfiguration();
        return configuration == null ? notConfigured() : toResponse(configuration);
    }

    @Override
    public ProjectAiQwenCredentialRespVO saveConfiguration(String apiKey, String apiHost,
            String chatModel, String embeddingModel) {
        String normalizedApiHost = validateConfiguration(apiKey, apiHost);
        chatModel = validateModel(chatModel, "对话模型");
        embeddingModel = validateModel(embeddingModel, "向量模型");
        String normalizedApiKey = apiKey.trim();

        char[] candidate = normalizedApiKey.toCharArray();
        try {
            probeEmbedding(candidate, normalizedApiHost, embeddingModel);
            probeChat(candidate, normalizedApiHost, chatModel);
        } finally {
            java.util.Arrays.fill(candidate, '\0');
        }

        ProjectAiQwenCredentialDO configuration = new ProjectAiQwenCredentialDO();
        configuration.setTenantId(TenantContextHolder.getRequiredTenantId());
        configuration.setApiKey(normalizedApiKey);
        configuration.setApiHost(normalizedApiHost);
        configuration.setChatModel(chatModel);
        configuration.setEmbeddingModel(embeddingModel);
        try {
            if (credentialMapper.saveConfiguration(configuration) <= 0) {
                throw exception(AI_QWEN_CREDENTIAL_PERSISTENCE_FAILED);
            }
        } catch (RuntimeException ex) {
            if (ex instanceof cn.iocoder.yudao.framework.common.exception.ServiceException) {
                throw ex;
            }
            throw exception(AI_QWEN_CREDENTIAL_PERSISTENCE_FAILED);
        }
        return toResponse(currentConfiguration());
    }

    private void probeEmbedding(char[] candidate, String apiHost, String embeddingModel) {
        try {
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("model", embeddingModel.trim());
            request.put("input", Collections.singletonList(PROBE_TEXT));
            request.put("dimensions", EMBEDDING_DIMENSION);
            request.put("encoding_format", "float");
            Map<String, Object> body = exchange(candidate,
                    ProjectQwenApiUrlResolver.embeddingEndpoint(apiHost, embeddingEndpoint), request);
            Object data = body.get("data");
            if (!(data instanceof List) || ((List<?>) data).isEmpty()
                    || !validEmbedding(((List<?>) data).get(0))) {
                throw new IllegalStateException("百炼返回的向量结果不可用");
            }
        } catch (RuntimeException ex) {
            String reason = upstreamMessage(ex);
            log.warn("[probeEmbedding][Qwen 向量服务验证失败 reason={}]", reason);
            throw exception(AI_QWEN_CREDENTIAL_EMBEDDING_TEST_FAILED, reason);
        }
    }

    private void probeChat(char[] candidate, String apiHost, String chatModel) {
        try {
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("model", chatModel.trim());
            Map<String, String> message = new LinkedHashMap<>();
            message.put("role", "user");
            message.put("content", PROBE_TEXT);
            request.put("messages", Collections.singletonList(message));
            Map<String, Object> body = exchange(candidate,
                    ProjectQwenApiUrlResolver.chatEndpoint(apiHost, chatEndpoint), request);
            Object choices = body.get("choices");
            if (!(choices instanceof List) || ((List<?>) choices).isEmpty()
                    || !validChatChoice(((List<?>) choices).get(0))) {
                throw new IllegalStateException("百炼返回的对话结果不可用");
            }
        } catch (RuntimeException ex) {
            String reason = upstreamMessage(ex);
            log.warn("[probeChat][Qwen 对话服务验证失败 reason={}]", reason);
            throw exception(AI_QWEN_CREDENTIAL_CHAT_TEST_FAILED, reason);
        }
    }

    private Map<String, Object> exchange(char[] candidate, String endpoint, Map<String, Object> request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(new String(candidate));
        ResponseEntity<Map> response = restTemplate.exchange(endpoint.trim(), HttpMethod.POST,
                new HttpEntity<>(request, headers), Map.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new IllegalStateException("百炼未返回可用内容");
        }
        return response.getBody();
    }

    @SuppressWarnings("unchecked")
    private boolean validEmbedding(Object item) {
        if (!(item instanceof Map)) {
            return false;
        }
        Object embedding = ((Map<String, Object>) item).get("embedding");
        if (!(embedding instanceof List) || ((List<?>) embedding).size() != EMBEDDING_DIMENSION) {
            return false;
        }
        for (Object value : (List<?>) embedding) {
            if (!(value instanceof Number) || !Double.isFinite(((Number) value).doubleValue())) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private boolean validChatChoice(Object choice) {
        if (!(choice instanceof Map)) {
            return false;
        }
        Object message = ((Map<String, Object>) choice).get("message");
        if (!(message instanceof Map)) {
            return false;
        }
        Object content = ((Map<String, Object>) message).get("content");
        return content instanceof String && !isBlank((String) content);
    }

    private String validateConfiguration(String apiKey, String apiHost) {
        if (isBlank(apiKey) || apiKey.trim().length() > 2048) {
            throw exception(AI_QWEN_CREDENTIAL_INVALID).setMessage("API Key 不能为空");
        }
        try {
            return ProjectQwenApiUrlResolver.normalize(apiHost);
        } catch (IllegalArgumentException ex) {
            throw exception(AI_QWEN_CREDENTIAL_INVALID).setMessage(ex.getMessage());
        }
    }

    private ProjectAiQwenCredentialDO currentConfiguration() {
        return credentialMapper.selectByTenantId(TenantContextHolder.getRequiredTenantId());
    }

    private ProjectAiQwenCredentialRespVO notConfigured() {
        return new ProjectAiQwenCredentialRespVO().setConfigured(false)
                .setChatModel(chatModel).setEmbeddingModel(embeddingModel);
    }

    private ProjectAiQwenCredentialRespVO toResponse(ProjectAiQwenCredentialDO configuration) {
        if (configuration == null || isBlank(configuration.getApiKey())) {
            return notConfigured();
        }
        return new ProjectAiQwenCredentialRespVO()
                .setConfigured(true)
                .setApiKey(configuration.getApiKey())
                .setApiHost(configuration.getApiHost())
                .setChatModel(isBlank(configuration.getChatModel()) ? chatModel : configuration.getChatModel())
                .setEmbeddingModel(isBlank(configuration.getEmbeddingModel()) ? embeddingModel : configuration.getEmbeddingModel())
                .setUpdateTime(configuration.getUpdateTime());
    }

    private String upstreamMessage(RuntimeException ex) {
        if (ex instanceof HttpStatusCodeException) {
            HttpStatusCodeException statusException = (HttpStatusCodeException) ex;
            String responseBody = statusException.getResponseBodyAsString();
            return isBlank(responseBody) ? statusException.getStatusText() : responseBody;
        }
        return isBlank(ex.getMessage()) ? ex.getClass().getSimpleName() : ex.getMessage();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String validateModel(String value, String label) {
        if (isBlank(value) || value.trim().length() > 128) {
            throw exception(AI_QWEN_CREDENTIAL_INVALID).setMessage(label + "不能为空且不能超过 128 个字符");
        }
        return value.trim();
    }

}
