package com.pawcare.common.storage;

import com.pawcare.common.exception.BusinessRuleException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates uploaded care photos against MIME spoofing, oversized payloads,
 * unsupported image formats, and path traversal characters in filenames.
 */
@Component
public class ImageUploadValidator {

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private final StorageProperties storageProperties;

    public ImageUploadValidator(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    public record ValidatedImage(
            String contentType,
            String extension,
            String safeOriginalFilename,
            byte[] content
    ) {
    }

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Vui lòng chọn một tệp ảnh để tải lên.");
        }

        long maxBytes = storageProperties.getMaxPhotoSizeBytes();
        if (file.getSize() > maxBytes) {
            long maxMb = Math.max(1L, maxBytes / (1024L * 1024L));
            throw new BusinessRuleException("Dung lượng ảnh vượt quá giới hạn cho phép (" + maxMb + " MB).");
        }

        String declaredMime = normalizeMime(file.getContentType());
        if (declaredMime == null || !ALLOWED_MIME_TYPES.contains(declaredMime)) {
            throw new BusinessRuleException("Định dạng ảnh không được hỗ trợ. Chỉ chấp nhận JPEG, PNG hoặc WebP.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessRuleException("Không thể đọc nội dung tệp ảnh tải lên.");
        }

        if (bytes.length == 0) {
            throw new BusinessRuleException("Tệp ảnh rỗng.");
        }
        if (bytes.length > maxBytes) {
            long maxMb = Math.max(1L, maxBytes / (1024L * 1024L));
            throw new BusinessRuleException("Dung lượng ảnh vượt quá giới hạn cho phép (" + maxMb + " MB).");
        }

        String detectedMime = detectMimeByMagicBytes(bytes);
        if (detectedMime == null) {
            throw new BusinessRuleException("Nội dung tệp không phải ảnh JPEG, PNG hoặc WebP hợp lệ (phát hiện tệp giả mạo định dạng).");
        }
        if (!detectedMime.equals(declaredMime)) {
            throw new BusinessRuleException("Kiểu MIME khai báo không khớp với dữ liệu thực tế của tệp ảnh.");
        }

        String ext = extensionForMime(detectedMime);
        String safeName = sanitizeDisplayFilename(file.getOriginalFilename(), ext);
        return new ValidatedImage(detectedMime, ext, safeName, bytes);
    }

    private String detectMimeByMagicBytes(byte[] data) {
        // JPEG: FF D8 FF
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A) {
            return "image/png";
        }
        // WebP: RIFF....WEBP
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private String normalizeMime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        int semicolon = lower.indexOf(';');
        if (semicolon > 0) {
            lower = lower.substring(0, semicolon).trim();
        }
        if ("image/jpg".equals(lower)) {
            return "image/jpeg";
        }
        return lower;
    }

    private String extensionForMime(String mime) {
        return switch (mime) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new BusinessRuleException("Định dạng ảnh không được hỗ trợ.");
        };
    }

    private String sanitizeDisplayFilename(String rawFilename, String fallbackExt) {
        if (rawFilename == null || rawFilename.isBlank()) {
            return "photo." + fallbackExt;
        }
        // Strip any directory traversal or Windows/Unix path prefixes
        String base = rawFilename.replace("\\", "/");
        int lastSlash = base.lastIndexOf('/');
        if (lastSlash >= 0) {
            base = base.substring(lastSlash + 1);
        }
        base = base.replaceAll("[\\r\\n\\x00]", "").trim();
        if (base.isBlank() || base.equals(".") || base.equals("..")) {
            return "photo." + fallbackExt;
        }
        if (base.length() > 240) {
            base = base.substring(base.length() - 240);
        }
        return base;
    }
}
