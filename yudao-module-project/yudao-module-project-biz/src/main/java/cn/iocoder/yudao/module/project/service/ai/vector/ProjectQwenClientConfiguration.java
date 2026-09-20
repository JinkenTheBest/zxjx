package cn.iocoder.yudao.module.project.service.ai.vector;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

final class ProjectQwenClientConfiguration {

    private ProjectQwenClientConfiguration() {
    }

    static RestTemplate create(RestTemplateBuilder builder, long connectTimeoutMs, long readTimeoutMs) {
        if (connectTimeoutMs < 1 || readTimeoutMs < 1) {
            throw new IllegalArgumentException("Qwen HTTP timeouts must be positive");
        }
        return builder
                .setConnectTimeout(Duration.ofMillis(connectTimeoutMs))
                .setReadTimeout(Duration.ofMillis(readTimeoutMs))
                .build();
    }

}
