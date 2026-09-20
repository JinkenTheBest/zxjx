package cn.iocoder.yudao.module.project.service.ai.vector.source;

import cn.hutool.crypto.digest.DigestUtil;
final class ProjectKnowledgeSourceSupport {

    private ProjectKnowledgeSourceSupport() {
    }

    static void append(StringBuilder content, String label, Object value) {
        if (value == null) {
            return;
        }
        String text = value instanceof String ? ((String) value).trim() : String.valueOf(value);
        if (!text.isEmpty()) {
            content.append(label).append(": ").append(text).append('\n');
        }
    }

    static String hash(String content) {
        return DigestUtil.sha256Hex(content);
    }

}
