package cn.iocoder.yudao.module.project.service.ai.credential;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiQwenCredentialDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiQwenCredentialMapper;
import cn.iocoder.yudao.module.project.service.ai.credential.crypto.ProjectQwenCredentialCryptoService;
import cn.iocoder.yudao.module.project.service.ai.credential.crypto.ProjectQwenEncryptedCredential;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectQwenCredentialAccessorImplTest extends BaseMockitoUnitTest {

    private static final long TENANT_ID = 164L;

    @Mock
    private ProjectAiQwenCredentialMapper credentialMapper;
    @Mock
    private ProjectQwenCredentialCryptoService cryptoService;

    private ProjectQwenCredentialAccessorImpl accessor;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        accessor = new ProjectQwenCredentialAccessorImpl();
        ReflectionTestUtils.setField(accessor, "credentialMapper", credentialMapper);
        ReflectionTestUtils.setField(accessor, "cryptoService", cryptoService);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void resolvesOnlyCurrentTenantEnabledCredential() {
        ProjectAiQwenCredentialDO credential = new ProjectAiQwenCredentialDO();
        credential.setTenantId(TENANT_ID);
        credential.setStatus(0);
        credential.setCiphertext(new byte[]{1, 2});
        credential.setNonce(new byte[]{3, 4});
        credential.setKeyVersion("v1");
        credential.setFingerprint("fingerprint");
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(credential);
        char[] plaintext = "unit-only-credential".toCharArray();
        when(cryptoService.decrypt(eq(TENANT_ID), any(ProjectQwenEncryptedCredential.class)))
                .thenReturn(plaintext);

        assertArrayEquals(plaintext, accessor.getCurrentCredential());
        verify(credentialMapper).selectByTenantId(TENANT_ID);
        verify(cryptoService).decrypt(eq(TENANT_ID), any(ProjectQwenEncryptedCredential.class));
    }

    @Test
    void rejectsMissingOrDisabledCredential() {
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(null);
        assertThrows(IllegalStateException.class, accessor::getCurrentCredential);

        ProjectAiQwenCredentialDO disabled = new ProjectAiQwenCredentialDO();
        disabled.setStatus(1);
        when(credentialMapper.selectByTenantId(TENANT_ID)).thenReturn(disabled);
        assertThrows(IllegalStateException.class, accessor::getCurrentCredential);
    }

}
