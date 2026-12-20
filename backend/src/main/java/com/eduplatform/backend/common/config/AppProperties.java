package com.eduplatform.backend.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        boolean seedDemoData,
        JwtProps jwt,
        CorsProps cors,
        StorageProps storage,
        ExamProps exam,
        AiProps ai
) {
    public record JwtProps(String secret, long accessExpirationMs, long refreshExpirationMs) {}
    public record CorsProps(String allowedOrigins) {}
    public record StorageProps(
            String mode,
            String localDir,
            String publicBaseUrl,
            String bucket,
            String region,
            String accessKey,
            String secretKey,
            String internalEndpoint,
            String publicEndpoint,
            long maxFileSizeBytes,
            int presignExpiryMinutes
    ) {}
    public record ExamProps(int submitGraceSeconds, long autoSubmitPollMs) {}
    public record AiProps(
            String geminiApiKey,
            String geminiModel,
            String geminiBaseUrl,
            double confidenceThreshold,
            long workerPollMs,
            int maxRetries
    ) {}
}
