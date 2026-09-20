package cn.iocoder.yudao.module.project.service.ai.credential.crypto;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectQwenCredentialCryptoServiceImplTest {

    private static final String TEST_CREDENTIAL = "qwen-unit-credential-sentinel";
    private static final String AUTHORIZATION = "Authorization: Bearer " + TEST_CREDENTIAL;

    @Test
    void testEncryptDecrypt_usesRandomGcmNonceExactAadAndTenantBoundFingerprint() throws Exception {
        ProjectQwenTestMasterKeyProvider masterKeyProvider = new ProjectQwenTestMasterKeyProvider();
        ProjectQwenCredentialCryptoService service = service(masterKeyProvider, new SecureRandom());

        char[] firstInput = TEST_CREDENTIAL.toCharArray();
        ProjectQwenEncryptedCredential first = service.encrypt(7L, firstInput);
        char[] secondInput = TEST_CREDENTIAL.toCharArray();
        ProjectQwenEncryptedCredential second = service.encrypt(7L, secondInput);
        char[] otherTenantInput = TEST_CREDENTIAL.toCharArray();
        ProjectQwenEncryptedCredential otherTenant = service.encrypt(8L, otherTenantInput);

        assertAllZero(firstInput);
        assertAllZero(secondInput);
        assertAllZero(otherTenantInput);
        assertEquals(12, first.getNonce().length);
        assertNotEquals(toHex(first.getNonce()), toHex(second.getNonce()));
        assertTrue(first.getFingerprint().matches("[0-9a-f]{64}"));
        assertEquals(first.getFingerprint(), second.getFingerprint());
        assertNotEquals(first.getFingerprint(), otherTenant.getFingerprint());
        assertEquals(expectedFingerprint(7L, TEST_CREDENTIAL, masterKeyProvider.copyFingerprintSubKey()),
                first.getFingerprint());
        assertEquals(TEST_CREDENTIAL, new String(decryptWithExactAad(first, 7L,
                masterKeyProvider.copyAesKey())));

        char[] decrypted = service.decrypt(7L, first);
        try {
            assertArrayEquals(TEST_CREDENTIAL.toCharArray(), decrypted);
        } finally {
            Arrays.fill(decrypted, '\0');
        }
        assertSanitized(first.toString());
    }

    @Test
    void testDecrypt_rejectsCrossTenantCrossVersionAndTamperingWithStableSanitizedFailure() {
        ProjectQwenTestMasterKeyProvider masterKeyProvider = new ProjectQwenTestMasterKeyProvider();
        ProjectQwenCredentialCryptoService service = service(masterKeyProvider, new SecureRandom());
        ProjectQwenEncryptedCredential encrypted = service.encrypt(42L, TEST_CREDENTIAL.toCharArray());

        assertDecryptionFailure(service, 43L, encrypted);
        assertDecryptionFailure(service, 42L, copyWithVersion(encrypted,
                ProjectQwenTestMasterKeyProvider.SECOND_VERSION));
        assertDecryptionFailure(service, 42L, copyWithMutatedCiphertext(encrypted, 0));
        assertDecryptionFailure(service, 42L,
                copyWithMutatedCiphertext(encrypted, encrypted.getCiphertext().length - 1));
        assertDecryptionFailure(service, 42L, copyWithMutatedNonce(encrypted));
    }

    @Test
    void testMasterKeyAndEncryptedCredential_neverExposeMutableInternalArrays() throws Exception {
        byte[] aesKey = bytes(0x21, 32);
        byte[] fingerprintSubKey = bytes(0x61, 48);
        ProjectQwenMasterKey masterKey = new ProjectQwenMasterKey("kms-v1", aesKey, fingerprintSubKey);
        Arrays.fill(aesKey, (byte) 0);
        Arrays.fill(fingerprintSubKey, (byte) 0);

        byte[] firstAesCopy = masterKey.getAesKey();
        byte[] secondAesCopy = masterKey.getAesKey();
        byte[] firstFingerprintCopy = masterKey.getFingerprintSubKey();
        assertNotSame(firstAesCopy, secondAesCopy);
        assertFalse(allZero(firstAesCopy));
        Arrays.fill(firstAesCopy, (byte) 0);
        Arrays.fill(firstFingerprintCopy, (byte) 0);
        assertFalse(allZero(masterKey.getAesKey()));
        assertFalse(allZero(masterKey.getFingerprintSubKey()));
        assertSanitized(masterKey.toString());

        byte[] ciphertext = bytes(0x31, 32);
        byte[] nonce = bytes(0x71, 12);
        ProjectQwenEncryptedCredential encrypted = new ProjectQwenEncryptedCredential(ciphertext, nonce,
                "kms-v1", "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        Arrays.fill(ciphertext, (byte) 0);
        Arrays.fill(nonce, (byte) 0);
        byte[] ciphertextCopy = encrypted.getCiphertext();
        byte[] nonceCopy = encrypted.getNonce();
        assertFalse(allZero(ciphertextCopy));
        assertFalse(allZero(nonceCopy));
        Arrays.fill(ciphertextCopy, (byte) 0);
        Arrays.fill(nonceCopy, (byte) 0);
        assertFalse(allZero(encrypted.getCiphertext()));
        assertFalse(allZero(encrypted.getNonce()));

        masterKey.close();
        assertMasterKeyDestroyed(masterKey);
    }

    @Test
    void testProviderResolution_isLazyAndFailsClosedForMissingMultipleOrUnknownVersion() {
        ProjectQwenCredentialCryptoService missing = serviceWithoutProvider(new SecureRandom());
        IllegalStateException missingFailure = assertThrows(IllegalStateException.class,
                () -> missing.encrypt(1L, TEST_CREDENTIAL.toCharArray()));
        assertEquals("Qwen credential encryption key is unavailable", missingFailure.getMessage());
        assertSanitized(missingFailure.toString());

        StaticListableBeanFactory multipleFactory = new StaticListableBeanFactory();
        multipleFactory.addBean("first", new ProjectQwenTestMasterKeyProvider());
        multipleFactory.addBean("second", new ProjectQwenTestMasterKeyProvider());
        ProjectQwenCredentialCryptoService multiple = new ProjectQwenCredentialCryptoServiceImpl(
                multipleFactory.getBeanProvider(ProjectQwenMasterKeyProvider.class), new SecureRandom());
        IllegalStateException multipleFailure = assertThrows(IllegalStateException.class,
                () -> multiple.encrypt(1L, TEST_CREDENTIAL.toCharArray()));
        assertEquals("Qwen credential encryption key is unavailable", multipleFailure.getMessage());
        assertSanitized(multipleFailure.toString());

        ProjectQwenCredentialCryptoService service = service(new ProjectQwenTestMasterKeyProvider(),
                new SecureRandom());
        ProjectQwenEncryptedCredential unknownVersion = new ProjectQwenEncryptedCredential(new byte[16],
                new byte[12], "unknown-version", repeat('0', 64));
        IllegalStateException unknownFailure = assertThrows(IllegalStateException.class,
                () -> service.decrypt(1L, unknownVersion));
        assertEquals("Qwen credential encryption key is unavailable", unknownFailure.getMessage());
        assertSanitized(unknownFailure.toString());
    }

    @Test
    void testSpringConstruction_doesNotRequireSecureRandomOrMasterKeyBean() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(ProjectQwenCredentialCryptoServiceImpl.class);
        context.refresh();
        try {
            ProjectQwenCredentialCryptoService service = context.getBean(ProjectQwenCredentialCryptoService.class);
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> service.encrypt(1L, TEST_CREDENTIAL.toCharArray()));
            assertEquals("Qwen credential encryption key is unavailable", failure.getMessage());
        } finally {
            context.close();
        }
    }

    @Test
    void testCryptoBoundary_rejectsInvalidTenantEmptyCredentialAndClosedMasterMaterial() throws Exception {
        ProjectQwenCredentialCryptoService service = service(new ProjectQwenTestMasterKeyProvider(),
                new SecureRandom());
        char[] zeroTenantInput = TEST_CREDENTIAL.toCharArray();
        IllegalArgumentException zeroTenantFailure = assertThrows(IllegalArgumentException.class,
                () -> service.encrypt(0L, zeroTenantInput));
        assertEquals("tenantId must be positive", zeroTenantFailure.getMessage());
        assertAllZero(zeroTenantInput);
        assertEquals("tenantId must be positive", assertThrows(IllegalArgumentException.class,
                () -> service.decrypt(-1L, new ProjectQwenEncryptedCredential(new byte[16], new byte[12],
                        "kms-v1", repeat('0', 64)))).getMessage());

        char[] empty = new char[0];
        assertEquals("Qwen credential must not be empty", assertThrows(IllegalArgumentException.class,
                () -> service.encrypt(1L, empty)).getMessage());
        char[] blank = "   ".toCharArray();
        assertEquals("Qwen credential must not be empty", assertThrows(IllegalArgumentException.class,
                () -> service.encrypt(1L, blank)).getMessage());
        assertAllZero(blank);

        ProjectQwenMasterKey closed = new ProjectQwenMasterKey("kms-v1", bytes(0x11, 32), bytes(0x51, 32));
        closed.close();
        assertEquals("Qwen credential encryption key material is closed",
                assertThrows(IllegalStateException.class, closed::getAesKey).getMessage());
        assertInvalidMasterKey(closed);
    }

    @Test
    void testInvalidMasterKeyVersionAndMaterial_failLoudWithoutLeakingSecrets() throws Exception {
        assertInvalidMasterKey(new ProjectQwenMasterKey(" ", bytes(0x11, 32), bytes(0x51, 32)));
        assertInvalidMasterKey(new ProjectQwenMasterKey(repeat('v', 65), bytes(0x11, 32), bytes(0x51, 32)));
        assertInvalidMasterKey(new ProjectQwenMasterKey("kms-v1", bytes(0x11, 16), bytes(0x51, 32)));
        assertInvalidMasterKey(new ProjectQwenMasterKey("kms-v1", bytes(0x11, 32), bytes(0x51, 31)));
        assertInvalidMasterKey(new ProjectQwenMasterKey("kms-v1", bytes(0x11, 32), bytes(0x11, 32)));
    }

    @Test
    void testSensitiveArrays_areClearedOnSuccessfulAndExceptionalPaths() throws Exception {
        ProjectQwenTestMasterKeyProvider successProvider = new ProjectQwenTestMasterKeyProvider();
        TrackingSecureRandom successRandom = new TrackingSecureRandom(false);
        ProjectQwenCredentialCryptoService successService = service(successProvider, successRandom);
        char[] successInput = TEST_CREDENTIAL.toCharArray();
        successService.encrypt(5L, successInput);
        assertAllZero(successInput);
        assertTrue(allZero(successRandom.getLastBytes()));
        assertMasterKeyDestroyed(successProvider.getLastIssued());

        ProjectQwenTestMasterKeyProvider failureProvider = new ProjectQwenTestMasterKeyProvider();
        TrackingSecureRandom failureRandom = new TrackingSecureRandom(true);
        ProjectQwenCredentialCryptoService failureService = service(failureProvider, failureRandom);
        char[] failureInput = TEST_CREDENTIAL.toCharArray();
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> failureService.encrypt(5L, failureInput));
        assertEquals("Qwen credential encryption failed", failure.getMessage());
        assertAllZero(failureInput);
        assertTrue(allZero(failureRandom.getLastBytes()));
        assertMasterKeyDestroyed(failureProvider.getLastIssued());
        assertSanitized(failure.toString());
    }

    private void assertInvalidMasterKey(ProjectQwenMasterKey invalidMasterKey) throws Exception {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        factory.addBean("invalid", new ProjectQwenMasterKeyProvider() {
            @Override
            public ProjectQwenMasterKey currentForEncryption() {
                return invalidMasterKey;
            }

            @Override
            public ProjectQwenMasterKey resolve(String keyVersion) {
                return invalidMasterKey;
            }
        });
        ProjectQwenCredentialCryptoService service = new ProjectQwenCredentialCryptoServiceImpl(
                factory.getBeanProvider(ProjectQwenMasterKeyProvider.class), new SecureRandom());
        char[] input = TEST_CREDENTIAL.toCharArray();
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.encrypt(1L, input));
        assertEquals("Qwen credential encryption key is invalid", failure.getMessage());
        assertAllZero(input);
        assertMasterKeyDestroyed(invalidMasterKey);
        assertSanitized(failure.toString());
    }

    private void assertDecryptionFailure(ProjectQwenCredentialCryptoService service, long tenantId,
                                         ProjectQwenEncryptedCredential encrypted) {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.decrypt(tenantId, encrypted));
        assertEquals("Qwen credential decryption failed", failure.getMessage());
        assertSanitized(failure.toString());
    }

    private ProjectQwenCredentialCryptoService service(ProjectQwenMasterKeyProvider provider,
                                                        SecureRandom secureRandom) {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        factory.addBean("projectQwenMasterKeyProvider", provider);
        ObjectProvider<ProjectQwenMasterKeyProvider> objectProvider =
                factory.getBeanProvider(ProjectQwenMasterKeyProvider.class);
        return new ProjectQwenCredentialCryptoServiceImpl(objectProvider, secureRandom);
    }

    private ProjectQwenCredentialCryptoService serviceWithoutProvider(SecureRandom secureRandom) {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        return new ProjectQwenCredentialCryptoServiceImpl(
                factory.getBeanProvider(ProjectQwenMasterKeyProvider.class), secureRandom);
    }

    private ProjectQwenEncryptedCredential copyWithVersion(ProjectQwenEncryptedCredential encrypted,
                                                            String keyVersion) {
        return new ProjectQwenEncryptedCredential(encrypted.getCiphertext(), encrypted.getNonce(), keyVersion,
                encrypted.getFingerprint());
    }

    private ProjectQwenEncryptedCredential copyWithMutatedCiphertext(ProjectQwenEncryptedCredential encrypted,
                                                                     int index) {
        byte[] ciphertext = encrypted.getCiphertext();
        ciphertext[index] ^= 1;
        return new ProjectQwenEncryptedCredential(ciphertext, encrypted.getNonce(), encrypted.getKeyVersion(),
                encrypted.getFingerprint());
    }

    private ProjectQwenEncryptedCredential copyWithMutatedNonce(ProjectQwenEncryptedCredential encrypted) {
        byte[] nonce = encrypted.getNonce();
        nonce[0] ^= 1;
        return new ProjectQwenEncryptedCredential(encrypted.getCiphertext(), nonce, encrypted.getKeyVersion(),
                encrypted.getFingerprint());
    }

    private char[] decryptWithExactAad(ProjectQwenEncryptedCredential encrypted, long tenantId, byte[] aesKey)
            throws Exception {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"),
                    new GCMParameterSpec(128, encrypted.getNonce()));
            cipher.updateAAD(exactAad(tenantId, encrypted.getKeyVersion()));
            return new String(cipher.doFinal(encrypted.getCiphertext()), StandardCharsets.UTF_8).toCharArray();
        } finally {
            Arrays.fill(aesKey, (byte) 0);
        }
    }

    private byte[] exactAad(long tenantId, String keyVersion) {
        byte[] tenant = Long.toString(tenantId).getBytes(StandardCharsets.UTF_8);
        byte[] credentialType = "qwen".getBytes(StandardCharsets.UTF_8);
        byte[] version = keyVersion.getBytes(StandardCharsets.UTF_8);
        byte[] aad = new byte[tenant.length + credentialType.length + version.length + 2];
        int offset = 0;
        System.arraycopy(tenant, 0, aad, offset, tenant.length);
        offset += tenant.length + 1;
        System.arraycopy(credentialType, 0, aad, offset, credentialType.length);
        offset += credentialType.length + 1;
        System.arraycopy(version, 0, aad, offset, version.length);
        return aad;
    }

    private String expectedFingerprint(long tenantId, String credential, byte[] fingerprintSubKey)
            throws Exception {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(fingerprintSubKey, "HmacSHA256"));
            mac.update(Long.toString(tenantId).getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            return toHex(mac.doFinal(credential.getBytes(StandardCharsets.UTF_8)));
        } finally {
            Arrays.fill(fingerprintSubKey, (byte) 0);
        }
    }

    private void assertMasterKeyDestroyed(ProjectQwenMasterKey masterKey) throws Exception {
        assertTrue(allZero(readByteArray(masterKey, "aesKey")));
        assertTrue(allZero(readByteArray(masterKey, "fingerprintSubKey")));
    }

    private byte[] readByteArray(Object target, String fieldName) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return (byte[]) field.get(target);
    }

    private void assertSanitized(String text) {
        assertFalse(text.contains(TEST_CREDENTIAL));
        assertFalse(text.contains(AUTHORIZATION));
        assertFalse(text.contains("ciphertext="));
        assertFalse(text.contains("nonce="));
    }

    private void assertAllZero(char[] value) {
        for (char character : value) {
            assertEquals('\0', character);
        }
    }

    private boolean allZero(byte[] value) {
        if (value == null) {
            return false;
        }
        for (byte item : value) {
            if (item != 0) {
                return false;
            }
        }
        return true;
    }

    private static byte[] bytes(int first, int length) {
        byte[] value = new byte[length];
        for (int i = 0; i < value.length; i++) {
            value[i] = (byte) (first + i);
        }
        return value;
    }

    private String toHex(byte[] value) {
        StringBuilder result = new StringBuilder(value.length * 2);
        for (byte item : value) {
            result.append(String.format("%02x", item & 0xff));
        }
        return result.toString();
    }

    private String repeat(char character, int count) {
        char[] value = new char[count];
        Arrays.fill(value, character);
        return new String(value);
    }

    private static final class TrackingSecureRandom extends SecureRandom {

        private final boolean fail;
        private byte[] lastBytes;

        private TrackingSecureRandom(boolean fail) {
            this.fail = fail;
        }

        @Override
        public void nextBytes(byte[] bytes) {
            lastBytes = bytes;
            Arrays.fill(bytes, (byte) 7);
            if (fail) {
                throw new IllegalStateException(AUTHORIZATION);
            }
        }

        private byte[] getLastBytes() {
            return lastBytes;
        }

    }

}
