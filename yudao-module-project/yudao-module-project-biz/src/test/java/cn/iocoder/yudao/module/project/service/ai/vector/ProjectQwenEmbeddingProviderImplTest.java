package cn.iocoder.yudao.module.project.service.ai.vector;

import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProjectQwenEmbeddingProviderImplTest {

    @Test
    void providerMustNotRetainGlobalApiKey() {
        assertThrows(NoSuchFieldException.class,
                () -> ProjectQwenEmbeddingProviderImpl.class.getDeclaredField("apiKey"));
    }

    @Test
    void testQwenHttpClient_rejectsUnboundedTimeoutConfiguration() {
        assertThrows(IllegalArgumentException.class,
                () -> ProjectQwenClientConfiguration.create(new RestTemplateBuilder(), 0, 30000));
        assertThrows(IllegalArgumentException.class,
                () -> ProjectQwenClientConfiguration.create(new RestTemplateBuilder(), 5000, 0));
    }

    @Test
    void testEmbed_usesOpenAiCompatibleQwen1024Contract() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        String endpoint = "http://localhost/qwen/embeddings";
        server.expect(requestTo(endpoint)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("text-embedding-v4"))
                .andExpect(jsonPath("$.input[0]").value("project drawing"))
                .andExpect(jsonPath("$.dimensions").value(1024))
                .andExpect(jsonPath("$.encoding_format").value("float"))
                .andRespond(withSuccess(responseJson(1024), MediaType.APPLICATION_JSON));

        char[] credential = "test-key".toCharArray();
        ProjectQwenEmbeddingProvider provider = new ProjectQwenEmbeddingProviderImpl(restTemplate,
                () -> credential, endpoint, "text-embedding-v4");
        List<Double> embedding = provider.embed("project drawing");

        assertEquals(1024, embedding.size());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new char[credential.length], credential);
        server.verify();
    }

    @Test
    void testEmbed_rejectsMissingCredentialAndWrongResponseDimension() {
        ProjectQwenEmbeddingProvider missingKey = new ProjectQwenEmbeddingProviderImpl(new RestTemplate(),
                () -> { throw new IllegalStateException("credential unavailable"); },
                "http://localhost/qwen/embeddings", "text-embedding-v4");
        assertThrows(IllegalStateException.class, () -> missingKey.embed("content"));

        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("http://localhost/qwen/embeddings"))
                .andRespond(withSuccess(responseJson(1), MediaType.APPLICATION_JSON));
        ProjectQwenEmbeddingProvider wrongDimension = new ProjectQwenEmbeddingProviderImpl(restTemplate,
                () -> "test-key".toCharArray(), "http://localhost/qwen/embeddings", "text-embedding-v4");
        assertThrows(IllegalStateException.class, () -> wrongDimension.embed("content"));
    }

    private String responseJson(int dimension) {
        String vector = String.join(",", Collections.nCopies(dimension, "0.25"));
        return "{\"data\":[{\"index\":0,\"embedding\":[" + vector + "]}],"
                + "\"model\":\"text-embedding-v4\"}";
    }

}
