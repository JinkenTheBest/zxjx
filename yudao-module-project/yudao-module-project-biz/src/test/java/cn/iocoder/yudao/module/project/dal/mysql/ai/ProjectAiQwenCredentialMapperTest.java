package cn.iocoder.yudao.module.project.dal.mysql.ai;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiQwenCredentialDO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MapperScan(basePackageClasses = ProjectAiQwenCredentialMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:project_ai_qwen_credential_mapper;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "DROP TABLE IF EXISTS project_ai_qwen_credential",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectAiQwenCredentialMapperTest extends BaseDbUnitTest {

    private static final long TENANT_ONE = 101L;
    private static final long TENANT_TWO = 202L;

    @Resource
    private ProjectAiQwenCredentialMapper credentialMapper;
    @Resource
    private DataSource dataSource;

    @BeforeEach
    void setUpSchema() {
        TenantContextHolder.setTenantId(TENANT_ONE);
        new JdbcTemplate(dataSource).execute("CREATE TABLE IF NOT EXISTS project_ai_qwen_credential ("
                + "id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, "
                + "ciphertext VARBINARY NOT NULL, nonce VARBINARY(12) NOT NULL, "
                + "key_version VARCHAR(64) NOT NULL, fingerprint VARCHAR(64) NOT NULL, "
                + "status TINYINT NOT NULL DEFAULT 0, version BIGINT NOT NULL DEFAULT 1, "
                + "creator VARCHAR(64), create_time TIMESTAMP, updater VARCHAR(64), "
                + "update_time TIMESTAMP, deleted TINYINT NOT NULL DEFAULT 0)");
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void doCopiesBinaryFieldsAndContainsNoPlaintextCredentialField() throws Exception {
        Set<String> fields = new HashSet<>();
        for (Field field : ProjectAiQwenCredentialDO.class.getDeclaredFields()) {
            fields.add(field.getName());
        }
        assertEquals(new HashSet<>(Arrays.asList("id", "ciphertext", "nonce", "keyVersion",
                "fingerprint", "status", "version")), fields);

        ProjectAiQwenCredentialDO credential = new ProjectAiQwenCredentialDO();
        byte[] ciphertext = new byte[]{1, 2, 3};
        byte[] nonce = new byte[]{4, 5, 6};
        credential.setCiphertext(ciphertext);
        credential.setNonce(nonce);
        ciphertext[0] = 9;
        nonce[0] = 8;

        assertArrayEquals(new byte[]{1, 2, 3}, credential.getCiphertext());
        assertArrayEquals(new byte[]{4, 5, 6}, credential.getNonce());
        byte[] returned = credential.getCiphertext();
        returned[1] = 7;
        assertArrayEquals(new byte[]{1, 2, 3}, credential.getCiphertext());
        assertFalse(fields.contains("apiKey"));
        assertFalse(fields.contains("plaintext"));
    }

    @Test
    void insertForcesInitialVersionAndStatusAndReadsOnlyCurrentTenant() {
        ProjectAiQwenCredentialDO first = credential(1, 2, 3, 9, 99L);
        assertEquals(1, credentialMapper.insertCredential(first));

        TenantContextHolder.setTenantId(TENANT_TWO);
        ProjectAiQwenCredentialDO second = credential(4, 5, 6, 1, 7L);
        assertEquals(1, credentialMapper.insertCredential(second));

        TenantContextHolder.setTenantId(TENANT_ONE);
        ProjectAiQwenCredentialDO actual = credentialMapper.selectByTenantId(TENANT_ONE);
        assertNotNull(actual);
        assertEquals(0, actual.getStatus());
        assertEquals(1L, actual.getVersion());
        assertArrayEquals(new byte[]{1, 2}, actual.getCiphertext());

        TenantContextHolder.setTenantId(TENANT_TWO);
        assertNull(credentialMapper.selectByTenantId(TENANT_ONE));
        assertNotNull(credentialMapper.selectByTenantId(TENANT_TWO));
    }

    @Test
    void tenantArgumentCannotOverrideCurrentTenantContext() {
        assertNull(credentialMapper.selectByTenantId(TENANT_TWO));
        ProjectAiQwenCredentialDO credential = credential(1, 2, 3, 0, 1L);
        credential.setTenantId(TENANT_TWO);
        assertThrows(IllegalArgumentException.class,
                () -> credentialMapper.insertCredential(credential));
        assertThrows(IllegalArgumentException.class,
                () -> credentialMapper.rotateByTenantAndVersion(TENANT_TWO, 1L,
                        new byte[]{1}, new byte[]{2}, "v2", "f2", 1));
        assertThrows(IllegalArgumentException.class,
                () -> credentialMapper.updateStatusByTenantAndVersion(TENANT_TWO, 1L, 1));
    }

    @Test
    void rotateAndStatusUseExpectedVersionAndOnlyUpdateWhitelistedColumns() {
        assertEquals(1, credentialMapper.insertCredential(credential(1, 2, 3, 0, 1L)));

        assertEquals(1, credentialMapper.rotateByTenantAndVersion(TENANT_ONE, 1L,
                new byte[]{9, 8}, new byte[]{7, 6}, "v2", "fingerprint-2", 1));
        assertEquals(0, credentialMapper.rotateByTenantAndVersion(TENANT_ONE, 1L,
                new byte[]{5}, new byte[]{4}, "stale", "stale", 0));

        ProjectAiQwenCredentialDO rotated = credentialMapper.selectByTenantId(TENANT_ONE);
        assertArrayEquals(new byte[]{9, 8}, rotated.getCiphertext());
        assertArrayEquals(new byte[]{7, 6}, rotated.getNonce());
        assertEquals("v2", rotated.getKeyVersion());
        assertEquals("fingerprint-2", rotated.getFingerprint());
        assertEquals(1, rotated.getStatus());
        assertEquals(2L, rotated.getVersion());

        assertEquals(1, credentialMapper.updateStatusByTenantAndVersion(TENANT_ONE, 2L, 0));
        assertEquals(0, credentialMapper.updateStatusByTenantAndVersion(TENANT_ONE, 2L, 1));
        ProjectAiQwenCredentialDO statusUpdated = credentialMapper.selectByTenantId(TENANT_ONE);
        assertEquals(0, statusUpdated.getStatus());
        assertEquals(3L, statusUpdated.getVersion());
        assertArrayEquals(new byte[]{9, 8}, statusUpdated.getCiphertext());
    }

    @Test
    void twoThreadsWithSameExpectedVersionHaveExactlyOneSuccessfulRotation() throws Exception {
        assertEquals(1, credentialMapper.insertCredential(credential(1, 2, 3, 0, 1L)));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = rotateInThread(executor, ready, start, new byte[]{8}, "thread-1");
            Future<Integer> second = rotateInThread(executor, ready, start, new byte[]{9}, "thread-2");
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int firstResult = first.get(10, TimeUnit.SECONDS);
            int secondResult = second.get(10, TimeUnit.SECONDS);
            assertEquals(1, firstResult + secondResult);
            assertEquals(2L, credentialMapper.selectByTenantId(TENANT_ONE).getVersion());
        } finally {
            executor.shutdownNow();
        }
    }

    private Future<Integer> rotateInThread(ExecutorService executor, CountDownLatch ready,
                                            CountDownLatch start, byte[] ciphertext, String keyVersion) {
        return executor.submit(() -> {
            TenantContextHolder.setTenantId(TENANT_ONE);
            ready.countDown();
            start.await();
            try {
                return credentialMapper.rotateByTenantAndVersion(TENANT_ONE, 1L,
                        ciphertext, new byte[]{1}, keyVersion, keyVersion, 1);
            } finally {
                TenantContextHolder.clear();
            }
        });
    }

    private ProjectAiQwenCredentialDO credential(int ciphertextFirst, int ciphertextSecond,
                                                  int nonceFirst, int status, long version) {
        ProjectAiQwenCredentialDO credential = new ProjectAiQwenCredentialDO();
        credential.setTenantId(TenantContextHolder.getRequiredTenantId());
        credential.setCiphertext(new byte[]{(byte) ciphertextFirst, (byte) ciphertextSecond});
        credential.setNonce(new byte[]{(byte) nonceFirst, 0});
        credential.setKeyVersion("v1");
        credential.setFingerprint("fingerprint-1");
        credential.setStatus(status);
        credential.setVersion(version);
        return credential;
    }

}
