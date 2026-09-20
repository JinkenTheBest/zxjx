package cn.iocoder.yudao.module.project.service.ai.credential.crypto;

import java.util.Arrays;

final class ProjectQwenTestMasterKeyProvider implements ProjectQwenMasterKeyProvider {

    static final String CURRENT_VERSION = "test-v1";
    static final String SECOND_VERSION = "test-v2";

    private static final byte[] AES_KEY = bytes(0x11);
    private static final byte[] FINGERPRINT_SUB_KEY = bytes(0x51);

    private ProjectQwenMasterKey lastIssued;

    @Override
    public ProjectQwenMasterKey currentForEncryption() {
        return issue(CURRENT_VERSION);
    }

    @Override
    public ProjectQwenMasterKey resolve(String keyVersion) {
        if (!CURRENT_VERSION.equals(keyVersion) && !SECOND_VERSION.equals(keyVersion)) {
            throw new IllegalStateException("unknown test key version");
        }
        return issue(keyVersion);
    }

    ProjectQwenMasterKey getLastIssued() {
        return lastIssued;
    }

    byte[] copyAesKey() {
        return Arrays.copyOf(AES_KEY, AES_KEY.length);
    }

    byte[] copyFingerprintSubKey() {
        return Arrays.copyOf(FINGERPRINT_SUB_KEY, FINGERPRINT_SUB_KEY.length);
    }

    private ProjectQwenMasterKey issue(String keyVersion) {
        lastIssued = new ProjectQwenMasterKey(keyVersion, AES_KEY, FINGERPRINT_SUB_KEY);
        return lastIssued;
    }

    private static byte[] bytes(int first) {
        byte[] value = new byte[32];
        for (int i = 0; i < value.length; i++) {
            value[i] = (byte) (first + i);
        }
        return value;
    }

}
