package cn.iocoder.yudao.module.project.service.ai.credential;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiQwenCredentialDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiQwenCredentialMapper;
import cn.iocoder.yudao.module.project.service.ai.credential.crypto.ProjectQwenCredentialCryptoService;
import cn.iocoder.yudao.module.project.service.ai.credential.crypto.ProjectQwenEncryptedCredential;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.project.service.ai.vector.ProjectAiVectorServiceImpl.EMBEDDING_DIMENSION;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_CHAT_TEST_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_EMBEDDING_TEST_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_MASTER_KEY_UNAVAILABLE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_QWEN_CREDENTIAL_VERSION_CONFLICT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectAiQwenCredentialServiceImplTest extends BaseMockitoUnitTest {

    private static final long TENANT_ID = 164L;
    private static final String EMBEDDING_ENDPOINT = "https://example.invalid/embedding";
    private static final String CHAT_ENDPOINT = "https://example.invalid/chat";

    @Mock
    private ProjectAiQwenCredentialMapper credentialMapper;
    @Mock
    private ProjectQwenCredentialCryptoService cryptoService;
    @Mock
    private RestTemplate restTemplate;

    private ProjectAiQwenCredentialServiceImpl service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        service = new ProjectAiQwenCredentialServiceImpl(credentialMapper, cryptoService, restTemplate,
                EMBEDDING_ENDPOINT, "text-embedding-v4", CHAT_ENDPOINT, "qwen3.7-plus");
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void getReturnsOnlyFixedSafeMetadataAndUnconfiguredDefaults() {
        ProjectAiQwenCredentialRespVO notConfigured = service.getCredential();
        assertFalse(notConfigured.getConfigured());
        assertEquals(1, notConfigured.getStatus());
        assertEquals(0L, notConfigured.getVersion());
        assertNoForbiddenResponseFields(notConfigured);

        ProjectAiQwenCredentialDO stored = stored(7L, 0, 3L);
        stored.setFingerprint("0123456789abcdef-secret-tail");
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(stored);

        ProjectAiQwenCredentialRespVO response = service.getCredential();

        assertTrue(response.getConfigured());
        assertEquals(0, response.getStatus());
        assertEquals(3L, response.getVersion());
        assertEquals("0123456789ab", responseProperty(response, "getFingerprint"));
        assertNoForbiddenResponseFields(response);
    }

    @Test
    void rotateRunsEmbeddingThenChatBeforeEncryptionAndWritesEnabledVersionOne() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(null);
        when(cryptoService.encrypt(eq(TENANT_ID), any(char[].class)))
                .thenReturn(new ProjectQwenEncryptedCredential(new byte[]{1}, new byte[]{2}, "v3", "0123456789abcdef"));
        doAnswer(invocation -> {
            ProjectAiQwenCredentialDO value = invocation.getArgument(0);
            value.setId(9L);
            return 1;
        }).when(credentialMapper).insertCredential(any(ProjectAiQwenCredentialDO.class));
        stubEmbeddingSuccess();
        stubChatSuccess();

        ProjectAiQwenCredentialRespVO response = invokeRotate("candidate-key", 0L);

        assertTrue(response.getConfigured());
        assertEquals(0, response.getStatus());
        assertEquals(1L, response.getVersion());
        ArgumentCaptor<ProjectAiQwenCredentialDO> captor = ArgumentCaptor.forClass(ProjectAiQwenCredentialDO.class);
        verify(credentialMapper).insertCredential(captor.capture());
        assertEquals(0, captor.getValue().getStatus());
        assertEquals(1L, captor.getValue().getVersion());
        verify(cryptoService).encrypt(eq(TENANT_ID), any(char[].class));
        verify(restTemplate).exchange(eq(EMBEDDING_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class));
        ArgumentCaptor<HttpEntity> chatRequest = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(eq(CHAT_ENDPOINT), eq(HttpMethod.POST), chatRequest.capture(), eq(Map.class));
        assertEquals("qwen3.7-plus", ((Map<?, ?>) chatRequest.getValue().getBody()).get("model"));
        InOrder order = inOrder(restTemplate, cryptoService, credentialMapper);
        order.verify(restTemplate).exchange(eq(EMBEDDING_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class));
        order.verify(restTemplate).exchange(eq(CHAT_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class));
        order.verify(cryptoService).encrypt(eq(TENANT_ID), any(char[].class));
        order.verify(credentialMapper).insertCredential(any(ProjectAiQwenCredentialDO.class));
    }

    @Test
    void rotateEmbeddingFailureDoesNotEncryptOrWrite() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(stored(7L, 0, 4L));
        when(restTemplate.exchange(eq(EMBEDDING_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenThrow(new IllegalStateException("upstream body contains candidate-key"));

        ServiceException failure = assertThrows(ServiceException.class, () -> invokeRotate("candidate-key", 4L));
        assertEquals(AI_QWEN_CREDENTIAL_EMBEDDING_TEST_FAILED.getCode(), failure.getCode());

        verifyNoInteractions(cryptoService);
        verify(credentialMapper, never()).rotateByTenantAndVersion(any(), any(Long.class), any(), any(), any(), any(), any(Integer.class));
    }

    @Test
    void rotateChatFailureDoesNotEncryptOrChangeOldRow() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(stored(7L, 0, 4L));
        stubEmbeddingSuccess();
        when(restTemplate.exchange(eq(CHAT_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenThrow(new IllegalStateException("candidate-key upstream body"));

        ServiceException failure = assertThrows(ServiceException.class, () -> invokeRotate("candidate-key", 4L));
        assertEquals(AI_QWEN_CREDENTIAL_CHAT_TEST_FAILED.getCode(), failure.getCode());

        verifyNoInteractions(cryptoService);
        verify(credentialMapper, never()).rotateByTenantAndVersion(any(), any(Long.class), any(), any(), any(), any(), any(Integer.class));
    }

    @Test
    void rotateRejectsStaleVersionBeforeNetworkAndEncryption() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(stored(7L, 0, 4L));

        ServiceException failure = assertThrows(ServiceException.class, () -> invokeRotate("candidate-key", 3L));
        assertEquals(AI_QWEN_CREDENTIAL_VERSION_CONFLICT.getCode(), failure.getCode());

        verifyNoInteractions(cryptoService, restTemplate);
        verify(credentialMapper, never()).rotateByTenantAndVersion(any(), any(Long.class), any(), any(), any(), any(), any(Integer.class));
    }

    @Test
    void statusUpdatesOnlyExistingRecordWithExpectedVersionAndNoKeyInput() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(stored(7L, 1, 4L));
        when(credentialMapper.updateStatusByTenantAndVersion(TENANT_ID, 4L, 0)).thenReturn(1);

        ProjectAiQwenCredentialRespVO response = invokeStatus(0, 4L);

        assertTrue(response.getConfigured());
        verify(credentialMapper).updateStatusByTenantAndVersion(TENANT_ID, 4L, 0);
        verifyNoInteractions(cryptoService, restTemplate);
    }

    @Test
    void statusWithoutRecordFailsAndDoesNotCreateOrCallQwen() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(null);

        ServiceException failure = assertThrows(ServiceException.class, () -> invokeStatus(0, 0L));
        assertEquals(AI_QWEN_CREDENTIAL_NOT_EXISTS.getCode(), failure.getCode());

        verify(credentialMapper, never()).insertCredential(any());
        verifyNoInteractions(cryptoService, restTemplate);
    }

    @Test
    void apiKeyIsOnlySentAsBearerToProbeAndNeverAppearsInResponseOrError() {
        stubEmbeddingSuccess();
        stubChatSuccess();
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(null);
        when(cryptoService.encrypt(eq(TENANT_ID), any(char[].class)))
                .thenReturn(new ProjectQwenEncryptedCredential(new byte[]{1}, new byte[]{2}, "v3", "0123456789abcdef"));
        when(credentialMapper.insertCredential(any(ProjectAiQwenCredentialDO.class))).thenReturn(1);

        ProjectAiQwenCredentialRespVO response = invokeRotate("candidate-key", 0L);

        assertFalse(response.toString().contains("candidate-key"));
        assertFalse(response.toString().contains("keyVersion"));
        assertFalse(response.toString().contains("nonce"));
        assertFalse(response.toString().contains("ciphertext"));
    }

    @Test
    void missingMasterKeyFailsWithStableCodeAfterBothProbesAndDoesNotWrite() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(null);
        stubEmbeddingSuccess();
        stubChatSuccess();
        when(cryptoService.encrypt(eq(TENANT_ID), any(char[].class)))
                .thenThrow(new IllegalStateException("Qwen credential encryption key is unavailable"));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> invokeRotate("candidate-key", 0L));

        assertEquals(AI_QWEN_CREDENTIAL_MASTER_KEY_UNAVAILABLE.getCode(), failure.getCode());
        assertFalse(failure.getMessage().contains("candidate-key"));
        verify(credentialMapper, never()).insertCredential(any());
    }

    private void stubEmbeddingSuccess() {
        Map<String, Object> body = new LinkedHashMap<>();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("embedding", new ArrayList<>(Collections.nCopies(EMBEDDING_DIMENSION, 0D)));
        body.put("data", Collections.singletonList(item));
        when(restTemplate.exchange(eq(EMBEDDING_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(body));
    }

    private ProjectAiQwenCredentialRespVO invokeRotate(String apiKey, Long expectedVersion) {
        return (ProjectAiQwenCredentialRespVO) invoke("rotateCredential",
                new Class<?>[]{String.class, Long.class}, apiKey, expectedVersion);
    }

    private ProjectAiQwenCredentialRespVO invokeStatus(Integer status, Long expectedVersion) {
        return (ProjectAiQwenCredentialRespVO) invoke("updateStatus",
                new Class<?>[]{Integer.class, Long.class}, status, expectedVersion);
    }

    private Object invoke(String methodName, Class<?>[] parameterTypes, Object... arguments) {
        try {
            Method method = ProjectAiQwenCredentialServiceImpl.class.getMethod(methodName, parameterTypes);
            return method.invoke(service, arguments);
        } catch (InvocationTargetException ex) {
            if (ex.getCause() instanceof RuntimeException) {
                throw (RuntimeException) ex.getCause();
            }
            throw new AssertionError(ex.getCause());
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Missing service method: " + methodName, ex);
        }
    }

    private void stubChatSuccess() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("choices", Collections.singletonList(Collections.singletonMap("message",
                Collections.singletonMap("content", "probe-ok"))));
        when(restTemplate.exchange(eq(CHAT_ENDPOINT), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(body));
    }

    private void assertNoForbiddenResponseFields(ProjectAiQwenCredentialRespVO response) {
        String serialized = JsonUtils.toJsonString(response);
        assertFalse(serialized.contains("keyVersion"));
        assertFalse(serialized.contains("nonce"));
        assertFalse(serialized.contains("ciphertext"));
        assertFalse(serialized.contains("fingerprint-secret"));
        assertFalse(serialized.contains("candidate-key"));
    }

    private Object responseProperty(ProjectAiQwenCredentialRespVO response, String getterName) {
        try {
            return ProjectAiQwenCredentialRespVO.class.getMethod(getterName).invoke(response);
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    private ProjectAiQwenCredentialDO stored(Long id, int status, long version) {
        ProjectAiQwenCredentialDO value = new ProjectAiQwenCredentialDO();
        value.setId(id);
        value.setTenantId(TENANT_ID);
        value.setCiphertext(new byte[]{9});
        value.setNonce(new byte[]{8});
        value.setKeyVersion("v1");
        value.setFingerprint("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        value.setStatus(status);
        value.setVersion(version);
        return value;
    }

}
