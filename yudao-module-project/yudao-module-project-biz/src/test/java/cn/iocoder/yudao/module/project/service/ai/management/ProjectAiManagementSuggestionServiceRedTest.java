package cn.iocoder.yudao.module.project.service.ai.management;

import cn.iocoder.yudao.module.project.service.ai.credential.ProjectQwenCredentialAccessor;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.net.SocketTimeoutException;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;

/**
 * RED contract for the independent management-suggestion boundary.
 *
 * These tests intentionally target a contract which is not present on the current
 * baseline. They must be run before production implementation is added.
 */
class ProjectAiManagementSuggestionServiceRedTest {

    private static final String ENDPOINT = "http://management-suggestion.test/chat";
    private static final String CONFIGURED_MODEL = "configured-management-model";
    private static final String FIXED_FAILURE = "AI_MANAGEMENT_SUGGESTION_UNAVAILABLE";
    private static final List<String> LEGAL_ACTION_CODES = Arrays.asList(
            "REVIEW_PROGRESS", "REVIEW_COST", "REVIEW_MATERIAL", "REVIEW_INVENTORY", "REVIEW_REPORT");

    @Test
    void acceptedFactsAreDeepFilteredBeforeOutboundPrompt() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(allOf(
                        containsString("progressRate"),
                        not(containsString("projectId")),
                        not(containsString("projectName")),
                        not(containsString("remarks")),
                        not(containsString("private source text")),
                        not(containsString("unknownMetric")))))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"choices\":[{\"message\":{\"content\":\"{\\\"suggestions\\\":["
                                + "{\\\"actionCode\\\":\\\"REVIEW_COST\\\","
                                + "\\\"priority\\\":\\\"high\\\","
                                + "\\\"text\\\":\\\"Review the cost ratio.\\\"}]}\"}}]}"));

        Map<String, Object> facts = safeFacts();

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", facts));

        assertEquals(ProjectAiManagementSuggestionService.Status.SUCCESS, result.getStatus());
        assertEquals(CONFIGURED_MODEL, result.getModelName());
        assertEquals(1, result.getSuggestions().size());
        assertEquals("REVIEW_COST", result.getSuggestions().get(0).getActionCode());
        assertTrue(LEGAL_ACTION_CODES.contains(result.getSuggestions().get(0).getActionCode()));
        assertNull(result.getFailureCode());
        server.verify();
    }

    @Test
    void unknownNestedFieldsAreRejectedWithoutSendingFacts() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        Map<String, Object> facts = safeFacts();
        facts.put("projectId", 9001L);
        facts.put("projectName", "secret-project-name");
        facts.put("remarks", "do not send this");
        facts.put("evidenceJson", Collections.singletonMap("raw", "private source text"));
        ((Map<String, Object>) facts.get("metrics")).put("unknownMetric", "must not pass");
        ((Map<String, Object>) ((List<?>) facts.get("findings")).get(0)).put("unexpected", "value");

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", facts));

        assertEquals(ProjectAiManagementSuggestionService.Status.DEGRADED, result.getStatus());
        assertEquals(FIXED_FAILURE, result.getFailureCode());
        assertTrue(result.getSuggestions().isEmpty());
        server.verify();
    }

    @Test
    void oversizedFactsAreRejectedWithoutOutboundCall() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        Map<String, Object> facts = safeFacts();
        ((Map<String, Object>) facts.get("metrics")).put("progressRate", repeat('x', 20_001));

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", facts));

        assertEquals(ProjectAiManagementSuggestionService.Status.DEGRADED, result.getStatus());
        assertEquals(FIXED_FAILURE, result.getFailureCode());
        assertTrue(result.getSuggestions().isEmpty());
        server.verify();
    }

    @Test
    void illegalActionCodeIsNeverReturnedAsManagementAdvice() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"choices\":[{\"message\":{\"content\":\"{\\\"suggestions\\\":[{\\\"actionCode\\\":\\\"__UNSUPPORTED_ACTION__\\\",\\\"priority\\\":\\\"high\\\",\\\"text\\\":\\\"unsafe\\\"}]}\"}}]}"));

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", safeFacts()));

        assertEquals(ProjectAiManagementSuggestionService.Status.DEGRADED, result.getStatus());
        assertEquals(FIXED_FAILURE, result.getFailureCode());
        assertTrue(result.getSuggestions().isEmpty());
        server.verify();
    }

    @Test
    void secretPatternsInModelOutputAreFixedDegradation() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"choices\":[{\"message\":{\"content\":\"{\\\"suggestions\\\":[{\\\"actionCode\\\":\\\"REVIEW_COST\\\",\\\"priority\\\":\\\"high\\\",\\\"text\\\":\\\"apiKey=do-not-leak\\\"}]}\"}}]}"));

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", safeFacts()));

        assertEquals(ProjectAiManagementSuggestionService.Status.DEGRADED, result.getStatus());
        assertEquals(FIXED_FAILURE, result.getFailureCode());
        assertTrue(result.getSuggestions().isEmpty());
        server.verify();
    }

    @Test
    void timeoutNon2xxEmptyAndMalformedResponsesUseTheSameFixedFailure() {
        for (String bodyAndStatus : Arrays.asList("500:", "200:", "200:not-json")) {
            RestTemplate restTemplate = new RestTemplate();
            MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
            String[] parts = bodyAndStatus.split(":", 2);
            HttpStatus status = Integer.parseInt(parts[0]) == 500 ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.OK;
            server.expect(requestTo(ENDPOINT)).andRespond(withStatus(status)
                    .contentType(MediaType.APPLICATION_JSON).body(parts.length == 1 ? "" : parts[1]));

            ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                    new ProjectAiManagementSuggestionService.Request("project", safeFacts()));

            assertEquals(ProjectAiManagementSuggestionService.Status.DEGRADED, result.getStatus());
            assertEquals(FIXED_FAILURE, result.getFailureCode());
            assertTrue(result.getSuggestions().isEmpty());
            server.verify();
        }
    }

    @Test
    void timeoutUsesTheSameFixedFailureWithoutLeakingTransportMessage() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withException(
                new SocketTimeoutException("apiKey=transport-secret")));

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", safeFacts()));

        assertEquals(ProjectAiManagementSuggestionService.Status.DEGRADED, result.getStatus());
        assertEquals(FIXED_FAILURE, result.getFailureCode());
        assertTrue(result.getSuggestions().isEmpty());
        assertTrue(result.getModelName() == null || !result.getModelName().contains("apiKey"));
        server.verify();
    }

    @Test
    void credentialAccessorIsTheOnlySecretSourceAndConfiguredModelIsReturned() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"choices\":[{\"message\":{\"content\":\"{\\\"suggestions\\\":[]}\"" +
                        "}}]}"));

        ProjectAiManagementSuggestionService.Result result = service(restTemplate).generate(
                new ProjectAiManagementSuggestionService.Request("project", safeFacts()));

        assertNotNull(result);
        assertEquals(CONFIGURED_MODEL, result.getModelName());
        server.verify();
    }

    @Test
    void managementSuggestionDtoBoundaryHasNoTenantOrSecretFields() {
        Set<String> requestFields = Arrays.stream(ProjectAiManagementSuggestionService.Request.class
                        .getDeclaredFields()).map(field -> field.getName()).collect(Collectors.toSet());
        Set<String> resultFields = Arrays.stream(ProjectAiManagementSuggestionService.Result.class
                        .getDeclaredFields()).map(field -> field.getName()).collect(Collectors.toSet());

        assertEquals(new HashSet<>(Arrays.asList("bizType", "facts")), requestFields);
        assertEquals(new HashSet<>(Arrays.asList("status", "suggestions", "modelName", "failureCode")), resultFields);
        assertTrue(requestFields.stream().noneMatch(this::isSecretOrTenantField));
        assertTrue(resultFields.stream().noneMatch(this::isSecretOrTenantField));
    }

    private ProjectAiManagementSuggestionService service(RestTemplate restTemplate) {
        ProjectQwenCredentialAccessor accessor = () -> "test-only-credential".toCharArray();
        return new ProjectAiManagementSuggestionServiceImpl(restTemplate, accessor, ENDPOINT, CONFIGURED_MODEL);
    }

    private Map<String, Object> safeFacts() {
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("bizType", "project");
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("progressRate", 80);
        metrics.put("riskScore", 0.8D);
        facts.put("metrics", metrics);
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("type", "COST_RATIO");
        finding.put("riskLevel", "medium");
        facts.put("findings", Collections.singletonList(finding));
        facts.put("appliedRules", Collections.singletonList(Collections.singletonMap("code", "COST_RATIO_V1")));
        return facts;
    }

    private String repeat(char value, int count) {
        StringBuilder result = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            result.append(value);
        }
        return result.toString();
    }

    private boolean isSecretOrTenantField(String fieldName) {
        String lower = fieldName.toLowerCase();
        return lower.contains("tenant") || lower.contains("apikey") || lower.contains("cipher")
                || lower.contains("nonce") || lower.contains("token") || lower.contains("prompt")
                || lower.contains("response");
    }
}
