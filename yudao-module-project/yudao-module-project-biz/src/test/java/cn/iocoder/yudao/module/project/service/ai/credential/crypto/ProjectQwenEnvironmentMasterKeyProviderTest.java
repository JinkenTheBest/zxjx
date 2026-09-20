package cn.iocoder.yudao.module.project.service.ai.credential.crypto;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectQwenEnvironmentMasterKeyProviderTest {

    private static final String CURRENT_VERSION = "kms-v2";
    private static final String HISTORICAL_VERSION = "kms-v1";
    private static final byte[] AES_KEY = bytes(0x10, 32);
    private static final byte[] FINGERPRINT_KEY = bytes(0x70, 48);

    @Test
    void testCurrentForEncryption_resolvesConfiguredMasterKeyWithDefensiveCopies() {
        Map<String, String> properties = validProperties();
        ProjectQwenEnvironmentMasterKeyProvider provider =
                new ProjectQwenEnvironmentMasterKeyProvider(properties);
        properties.put("PROJECT_QWEN_CREDENTIAL_AES_KEY", "changed-after-construction");

        ProjectQwenMasterKey first = provider.currentForEncryption();
        ProjectQwenMasterKey second = provider.currentForEncryption();
        byte[] firstAes = first.getAesKey();
        byte[] firstFingerprint = first.getFingerprintSubKey();
        firstAes[0] = 0;
        firstFingerprint[0] = 0;

        assertEquals(CURRENT_VERSION, first.getKeyVersion());
        assertArrayEquals(AES_KEY, second.getAesKey());
        assertArrayEquals(FINGERPRINT_KEY, second.getFingerprintSubKey());
        assertFalse(first == second);
    }

    @Test
    void testResolve_resolvesExplicitHistoricalVersionOnly() {
        Map<String, String> properties = validProperties();
        properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_KEY_VERSION", HISTORICAL_VERSION);
        properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_AES_KEY", base64(bytes(0x20, 32)));
        properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_FINGERPRINT_KEY", base64(bytes(0x40, 32)));
        ProjectQwenEnvironmentMasterKeyProvider provider =
                new ProjectQwenEnvironmentMasterKeyProvider(properties);

        ProjectQwenMasterKey historical = provider.resolve(HISTORICAL_VERSION);

        assertEquals(HISTORICAL_VERSION, historical.getKeyVersion());
        assertArrayEquals(bytes(0x20, 32), historical.getAesKey());
        assertArrayEquals(bytes(0x40, 32), historical.getFingerprintSubKey());
        assertThrows(IllegalStateException.class, () -> provider.resolve("kms-unknown"));
    }

    @Test
    void testResolve_rejectsDuplicateCurrentAndHistoricalVersion() {
        Map<String, String> properties = validProperties();
        properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_KEY_VERSION", CURRENT_VERSION);
        properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_AES_KEY", base64(bytes(0x20, 32)));
        properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_FINGERPRINT_KEY", base64(bytes(0x40, 32)));

        ProjectQwenEnvironmentMasterKeyProvider provider =
                new ProjectQwenEnvironmentMasterKeyProvider(properties);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> provider.resolve(CURRENT_VERSION));

        assertEquals("Qwen credential encryption master key is invalid", exception.getMessage());
    }

    @Test
    void testCurrentForEncryption_rejectsDuplicateHistoricalVersions() {
        assertUnavailable(propertiesWithDuplicateHistoricalVersions());
    }

    @Test
    void testResolve_rejectsDuplicateHistoricalVersions() {
        Map<String, String> properties = propertiesWithDuplicateHistoricalVersions();
        ProjectQwenEnvironmentMasterKeyProvider provider =
                new ProjectQwenEnvironmentMasterKeyProvider(properties);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> provider.resolve(HISTORICAL_VERSION));

        assertEquals("Qwen credential encryption master key is invalid", exception.getMessage());
    }

    @Test
    void testSpringEnvironment_readsOnlyExplicitMasterKeyProperties() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("PROJECT_QWEN_CREDENTIAL_KEY_VERSION", CURRENT_VERSION)
                .withProperty("PROJECT_QWEN_CREDENTIAL_AES_KEY", base64(AES_KEY))
                .withProperty("PROJECT_QWEN_CREDENTIAL_FINGERPRINT_KEY", base64(FINGERPRINT_KEY));

        ProjectQwenMasterKey masterKey = new ProjectQwenEnvironmentMasterKeyProvider(environment)
                .currentForEncryption();

        assertEquals(CURRENT_VERSION, masterKey.getKeyVersion());
        assertArrayEquals(AES_KEY, masterKey.getAesKey());
        assertArrayEquals(FINGERPRINT_KEY, masterKey.getFingerprintSubKey());
    }

    @Test
    void testMissingOrInvalidCurrentConfiguration_failsClosedWithoutFallback() {
        Map<String, String> missing = new HashMap<String, String>();
        missing.put("yudao.project.ai.qwen.api-key", "must-not-be-used");
        ProjectQwenEnvironmentMasterKeyProvider provider =
                new ProjectQwenEnvironmentMasterKeyProvider(missing);

        IllegalStateException exception = assertThrows(IllegalStateException.class, provider::currentForEncryption);

        assertEquals("Qwen credential encryption master key is unavailable", exception.getMessage());
        assertFalse(exception.getMessage().contains("must-not-be-used"));
    }

    @Test
    void testInvalidBase64AndKeyLengths_failClosed() {
        Map<String, String> invalidBase64 = validProperties();
        invalidBase64.put("PROJECT_QWEN_CREDENTIAL_AES_KEY", "not-base64");
        assertUnavailable(invalidBase64);

        Map<String, String> shortAes = validProperties();
        shortAes.put("PROJECT_QWEN_CREDENTIAL_AES_KEY", base64(bytes(0x10, 31)));
        assertUnavailable(shortAes);

        Map<String, String> shortFingerprint = validProperties();
        shortFingerprint.put("PROJECT_QWEN_CREDENTIAL_FINGERPRINT_KEY", base64(bytes(0x10, 31)));
        assertUnavailable(shortFingerprint);
    }

    @Test
    void testSameAesAndFingerprintKeys_failClosed() {
        Map<String, String> properties = validProperties();
        properties.put("PROJECT_QWEN_CREDENTIAL_FINGERPRINT_KEY", base64(AES_KEY));

        assertUnavailable(properties);
    }

    @Test
    void testBlankVersionAndHistoricalPartialConfiguration_failClosed() {
        Map<String, String> blankVersion = validProperties();
        blankVersion.put("PROJECT_QWEN_CREDENTIAL_KEY_VERSION", " ");
        assertUnavailable(blankVersion);

        Map<String, String> partialHistory = validProperties();
        partialHistory.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_KEY_VERSION", HISTORICAL_VERSION);
        partialHistory.put("PROJECT_QWEN_CREDENTIAL_HISTORY_1_AES_KEY", base64(AES_KEY));
        assertThrows(IllegalStateException.class,
                () -> new ProjectQwenEnvironmentMasterKeyProvider(partialHistory).resolve(HISTORICAL_VERSION));
    }

    @Test
    void testKeyMaterialNeverAppearsInFailureText() {
        Map<String, String> properties = validProperties();
        String encoded = properties.get("PROJECT_QWEN_CREDENTIAL_AES_KEY");
        properties.put("PROJECT_QWEN_CREDENTIAL_AES_KEY", encoded + "!");

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> new ProjectQwenEnvironmentMasterKeyProvider(properties).currentForEncryption());

        assertNotEquals(encoded, exception.getMessage());
        assertFalse(exception.getMessage().contains(new String(AES_KEY, StandardCharsets.ISO_8859_1)));
    }

    private Map<String, String> validProperties() {
        Map<String, String> properties = new HashMap<String, String>();
        properties.put("PROJECT_QWEN_CREDENTIAL_KEY_VERSION", CURRENT_VERSION);
        properties.put("PROJECT_QWEN_CREDENTIAL_AES_KEY", base64(AES_KEY));
        properties.put("PROJECT_QWEN_CREDENTIAL_FINGERPRINT_KEY", base64(FINGERPRINT_KEY));
        return properties;
    }

    private Map<String, String> propertiesWithDuplicateHistoricalVersions() {
        Map<String, String> properties = validProperties();
        for (int slot = 1; slot <= 2; slot++) {
            properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_" + slot + "_KEY_VERSION", HISTORICAL_VERSION);
            properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_" + slot + "_AES_KEY", base64(bytes(0x20 + slot, 32)));
            properties.put("PROJECT_QWEN_CREDENTIAL_HISTORY_" + slot + "_FINGERPRINT_KEY",
                    base64(bytes(0x40 + slot, 32)));
        }
        return properties;
    }

    private void assertUnavailable(Map<String, String> properties) {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> new ProjectQwenEnvironmentMasterKeyProvider(properties).currentForEncryption());
        assertEquals("Qwen credential encryption master key is invalid", exception.getMessage());
    }

    private static String base64(byte[] value) {
        return java.util.Base64.getEncoder().encodeToString(value);
    }

    private static byte[] bytes(int first, int length) {
        byte[] value = new byte[length];
        for (int i = 0; i < value.length; i++) {
            value[i] = (byte) (first + i);
        }
        return value;
    }

}
