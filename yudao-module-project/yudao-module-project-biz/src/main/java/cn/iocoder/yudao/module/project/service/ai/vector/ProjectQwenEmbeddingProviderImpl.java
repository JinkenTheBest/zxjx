package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.service.ai.credential.ProjectQwenCredentialAccessor;
import cn.iocoder.yudao.module.project.service.ai.credential.ProjectQwenApiUrlResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProjectQwenEmbeddingProviderImpl implements ProjectQwenEmbeddingProvider {

    private final RestTemplate restTemplate;
    private final ProjectQwenCredentialAccessor credentialAccessor;
    private final String endpoint;
    private final String model;

    @Autowired
    public ProjectQwenEmbeddingProviderImpl(RestTemplateBuilder restTemplateBuilder,
            ProjectQwenCredentialAccessor credentialAccessor,
            @Value("${yudao.project.ai.qwen.embedding-endpoint:https://dashscope.aliyuncs.com/compatible-mode/v1/embeddings}")
            String endpoint,
            @Value("${yudao.project.ai.qwen.embedding-model:text-embedding-v4}") String model,
            @Value("${yudao.project.ai.qwen.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${yudao.project.ai.qwen.read-timeout-ms:30000}") long readTimeoutMs) {
        this(ProjectQwenClientConfiguration.create(restTemplateBuilder, connectTimeoutMs, readTimeoutMs),
                credentialAccessor, endpoint, model);
    }

    public ProjectQwenEmbeddingProviderImpl(RestTemplate restTemplate,
            ProjectQwenCredentialAccessor credentialAccessor, String endpoint, String model) {
        this.restTemplate = restTemplate;
        this.credentialAccessor = credentialAccessor;
        this.endpoint = endpoint;
        this.model = model;
    }

    @Override
    public String getModel() {
        String model = credentialAccessor.getCurrentEmbeddingModel(this.model);
        if (model == null || model.trim().isEmpty()) {
            throw new IllegalStateException("Qwen embedding model is required");
        }
        return model.trim();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Double> embed(String text) {
        validateConfiguration();
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("embedding text cannot be blank");
        }
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", getModel());
        request.put("input", Collections.singletonList(text));
        request.put("dimensions", ProjectAiVectorServiceImpl.EMBEDDING_DIMENSION);
        request.put("encoding_format", "float");

        char[] credential = credentialAccessor.getCurrentCredential();
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(new String(credential));
            String requestEndpoint = ProjectQwenApiUrlResolver.embeddingEndpoint(
                    credentialAccessor.getCurrentApiHost(), endpoint);
            ResponseEntity<Map> response = restTemplate.exchange(requestEndpoint, HttpMethod.POST,
                    new HttpEntity<>(request, headers), Map.class);
            Map<String, Object> body = response.getBody();
            Object dataValue = body == null ? null : body.get("data");
            if (!(dataValue instanceof List) || ((List<?>) dataValue).isEmpty()) {
                throw new IllegalStateException("Qwen embedding response contains no data");
            }
            Object firstValue = ((List<?>) dataValue).get(0);
            if (!(firstValue instanceof Map)) {
                throw new IllegalStateException("Qwen embedding response data is invalid");
            }
            Object embeddingValue = ((Map<String, Object>) firstValue).get("embedding");
            if (!(embeddingValue instanceof List)) {
                throw new IllegalStateException("Qwen embedding response contains no vector");
            }
            List<?> rawEmbedding = (List<?>) embeddingValue;
            if (rawEmbedding.size() != ProjectAiVectorServiceImpl.EMBEDDING_DIMENSION) {
                throw new IllegalStateException("Qwen embedding dimension must be 1024, actual=" + rawEmbedding.size());
            }
            List<Double> embedding = new ArrayList<>(rawEmbedding.size());
            for (Object value : rawEmbedding) {
                if (!(value instanceof Number) || !Double.isFinite(((Number) value).doubleValue())) {
                    throw new IllegalStateException("Qwen embedding contains a non-finite value");
                }
                embedding.add(((Number) value).doubleValue());
            }
            return embedding;
        } finally {
            Arrays.fill(credential, '\0');
        }
    }

    private void validateConfiguration() {
        if (endpoint == null || endpoint.trim().isEmpty()) {
            throw new IllegalStateException("Qwen embedding endpoint is required");
        }
        getModel();
    }

}
