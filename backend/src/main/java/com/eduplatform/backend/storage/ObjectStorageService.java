package com.eduplatform.backend.storage;

import com.eduplatform.backend.common.config.AppProperties;
import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Supports two modes (SPEC §7.1, §7.2, §7.4):
 * - "s3": Uses MINIO_INTERNAL_ENDPOINT for backend reads and MINIO_PUBLIC_ENDPOINT to sign Presigned URLs.
 * - "local": Local filesystem fallback for dev/test when Docker/MinIO daemon is not running.
 */
@Service
public class ObjectStorageService {
    private static final Logger log = LoggerFactory.getLogger(ObjectStorageService.class);
    private static final Set<String> ALLOWED_MIME = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Map<String, String> EXT_MAP = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );

    private final AppProperties.StorageProps cfg;

    public ObjectStorageService(AppProperties properties) {
        this.cfg = properties.storage();
    }

    public record PresignedUploadResponse(String objectKey, String uploadUrl, String publicUrl, String method) {}

    public PresignedUploadResponse createPresignedUpload(String folder, String contentType, long fileSizeBytes) {
        if (contentType == null || !ALLOWED_MIME.contains(contentType.toLowerCase())) {
            throw new BusinessException(ErrorCode.STORAGE_INVALID_FILE);
        }
        long maxBytes = cfg.maxFileSizeBytes() > 0 ? cfg.maxFileSizeBytes() : 5L * 1024 * 1024;
        if (fileSizeBytes <= 0 || fileSizeBytes > maxBytes) {
            throw new BusinessException(ErrorCode.STORAGE_INVALID_FILE, "Dung lượng ảnh phải lớn hơn 0 và tối đa 5MB.");
        }
        String safeFolder = (folder == null || folder.isBlank()) ? "uploads" : folder.replaceAll("[^a-zA-Z0-9_-]", "");
        String objectKey = safeFolder + "/" + UUID.randomUUID() + EXT_MAP.get(contentType.toLowerCase());

        if ("s3".equalsIgnoreCase(cfg.mode())) {
            return createS3Presigned(objectKey, contentType);
        }
        String base = cfg.publicBaseUrl() != null ? cfg.publicBaseUrl() : "http://localhost:8080";
        String url = base + "/api/v1/storage/local/" + objectKey;
        return new PresignedUploadResponse(objectKey, url, url, "PUT");
    }

    public void saveLocal(String objectKey, byte[] bytes) {
        Path path = safeLocalPath(objectKey);
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, bytes);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Không thể lưu file cục bộ.");
        }
    }

    public byte[] loadLocal(String objectKey) {
        Path path = safeLocalPath(objectKey);
        if (!Files.exists(path)) return null;
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            return null;
        }
    }

    public byte[] downloadBytes(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return null;
        if ("s3".equalsIgnoreCase(cfg.mode())) {
            try (S3Client s3 = buildS3Client()) {
                ResponseBytes<GetObjectResponse> bytes = s3.getObjectAsBytes(GetObjectRequest.builder()
                        .bucket(cfg.bucket())
                        .key(objectKey)
                        .build());
                return bytes.asByteArray();
            } catch (Exception e) {
                log.warn("Failed to read S3 object {}: {}", objectKey, e.getMessage());
                return null;
            }
        }
        return loadLocal(objectKey);
    }

    public String getPublicUrl(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return null;
        if ("s3".equalsIgnoreCase(cfg.mode())) {
            return cfg.publicEndpoint() + "/" + cfg.bucket() + "/" + objectKey;
        }
        String base = cfg.publicBaseUrl() != null ? cfg.publicBaseUrl() : "http://localhost:8080";
        return base + "/api/v1/storage/local/" + objectKey;
    }

    private PresignedUploadResponse createS3Presigned(String objectKey, String contentType) {
        try (S3Presigner presigner = S3Presigner.builder()
                .endpointOverride(URI.create(cfg.publicEndpoint()))
                .region(Region.of(cfg.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(cfg.accessKey(), cfg.secretKey())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build()) {
            PutObjectRequest putReq = PutObjectRequest.builder()
                    .bucket(cfg.bucket())
                    .key(objectKey)
                    .contentType(contentType)
                    .build();
            PutObjectPresignRequest presignReq = PutObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(Math.max(1, cfg.presignExpiryMinutes())))
                    .putObjectRequest(putReq)
                    .build();
            String uploadUrl = presigner.presignPutObject(presignReq).url().toString();
            return new PresignedUploadResponse(objectKey, uploadUrl, getPublicUrl(objectKey), "PUT");
        }
    }

    private S3Client buildS3Client() {
        return S3Client.builder()
                .endpointOverride(URI.create(cfg.internalEndpoint()))
                .region(Region.of(cfg.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(cfg.accessKey(), cfg.secretKey())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    private Path safeLocalPath(String objectKey) {
        if (objectKey == null || objectKey.contains("..")) {
            throw new BusinessException(ErrorCode.STORAGE_INVALID_FILE, "Đường dẫn file không hợp lệ.");
        }
        Path root = Paths.get(cfg.localDir() != null ? cfg.localDir() : "./local-storage").toAbsolutePath().normalize();
        Path resolved = root.resolve(objectKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new BusinessException(ErrorCode.STORAGE_INVALID_FILE, "Đường dẫn file không hợp lệ.");
        }
        return resolved;
    }
}
