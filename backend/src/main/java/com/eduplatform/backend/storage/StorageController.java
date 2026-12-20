package com.eduplatform.backend.storage;

import com.eduplatform.backend.common.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/storage")
public class StorageController {
    private final ObjectStorageService storageService;

    public StorageController(ObjectStorageService storageService) {
        this.storageService = storageService;
    }

    public record PresignedUploadRequest(
            String folder,
            @NotBlank String contentType,
            @Positive long fileSizeBytes
    ) {}

    @PostMapping("/presigned-upload")
    public ApiResponse<ObjectStorageService.PresignedUploadResponse> presignedUpload(
            @Valid @RequestBody PresignedUploadRequest req) {
        return ApiResponse.ok(storageService.createPresignedUpload(req.folder(), req.contentType(), req.fileSizeBytes()));
    }

    @PutMapping("/local/**")
    public ResponseEntity<Void> uploadLocal(HttpServletRequest request, @RequestBody byte[] body) {
        String key = extractKey(request);
        storageService.saveLocal(key, body);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/local/**")
    public ResponseEntity<byte[]> downloadLocal(HttpServletRequest request) {
        String key = extractKey(request);
        byte[] bytes = storageService.loadLocal(key);
        if (bytes == null) return ResponseEntity.notFound().build();
        MediaType mt = key.endsWith(".png") ? MediaType.IMAGE_PNG
                : key.endsWith(".webp") ? MediaType.parseMediaType("image/webp")
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(mt).body(bytes);
    }

    private String extractKey(HttpServletRequest request) {
        String prefix = "/api/v1/storage/local/";
        String uri = request.getRequestURI();
        int idx = uri.indexOf(prefix);
        return idx >= 0 ? uri.substring(idx + prefix.length()) : "";
    }
}
