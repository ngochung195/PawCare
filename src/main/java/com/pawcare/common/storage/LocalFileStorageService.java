package com.pawcare.common.storage;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Local filesystem implementation of {@link FileStorageService}.
 * - Preserves legacy public avatar uploads via {@link #storeImage(MultipartFile, String)} under {@code UPLOAD_DIR}.
 * - Stores protected service care photos under {@code PRIVATE_UPLOAD_DIR} (outside source code and NOT exposed publicly).
 */
@Service
public class LocalFileStorageService implements FileStorageService {

    private static final long MAX_LEGACY_IMAGE_SIZE_BYTES = 2L * 1024L * 1024L; // 2MB
    private static final Map<String, String> ALLOWED_LEGACY_CONTENT_TYPES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );
    private static final Set<String> ALLOWED_LEGACY_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp");

    private static final Pattern SAFE_PREFIX_PATTERN = Pattern.compile("^[a-zA-Z0-9/_-]+$");
    private static final Pattern SAFE_EXT_PATTERN = Pattern.compile("^[a-z0-9]{1,10}$");

    private final StorageProperties properties;

    @Autowired
    public LocalFileStorageService(StorageProperties properties) {
        this.properties = properties;
    }

    public LocalFileStorageService(String uploadDir) {
        StorageProperties props = new StorageProperties();
        props.setUploadDir(uploadDir);
        props.setPrivateDir(uploadDir + "-private");
        this.properties = props;
    }

    // ==================== FileStorageService (Protected Care Photos) ====================

    @Override
    public StorageProvider provider() {
        return StorageProvider.LOCAL;
    }

    @Override
    public StoredFile store(StoreFileRequest request) {
        if (request == null || request.content() == null || request.content().length == 0) {
            throw new BusinessRuleException("Tệp tải lên không có dữ liệu.");
        }
        String prefix = sanitizePrefix(request.namespacePrefix());
        String ext = sanitizeExtension(request.fileExtension());
        String objectKey = prefix + "/" + UUID.randomUUID() + "." + ext;

        Path root = resolvePrivateRootDirectory();
        Path target = resolveSafePath(root, objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, request.content());
        } catch (IOException ex) {
            throw new BusinessRuleException("Không thể lưu tệp lên hệ thống lưu trữ nội bộ.");
        }
        return new StoredFile(StorageProvider.LOCAL, objectKey, request.content().length);
    }

    @Override
    public LoadedFile load(String objectKey) {
        Path root = resolvePrivateRootDirectory();
        Path target = resolveSafePath(root, objectKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Không tìm thấy tệp ảnh trong kho lưu trữ.");
        }
        try {
            return new LoadedFile(objectKey, Files.readAllBytes(target));
        } catch (IOException ex) {
            throw new BusinessRuleException("Không thể đọc tệp ảnh từ hệ thống lưu trữ.");
        }
    }

    @Override
    public void delete(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return;
        }
        Path root = resolvePrivateRootDirectory();
        Path target = resolveSafePath(root, objectKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // Best-effort cleanup on local filesystem
        }
    }

    @Override
    public String resolveUrl(String objectKey) {
        validateObjectKey(objectKey);
        return "local-private://" + objectKey;
    }

    // ==================== Legacy Public Avatar Uploads (Preserved) ====================

    public String storeImage(MultipartFile file, String subFolder) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Vui lòng chọn tệp ảnh hợp lệ.");
        }
        if (file.getSize() > MAX_LEGACY_IMAGE_SIZE_BYTES) {
            throw new BusinessRuleException("Ảnh tải lên vượt quá dung lượng tối đa 2MB.");
        }

        String contentType = file.getContentType();
        String extension = contentType == null ? null : ALLOWED_LEGACY_CONTENT_TYPES.get(contentType.toLowerCase(Locale.ROOT));
        if (extension == null) {
            throw new BusinessRuleException("Chỉ hỗ trợ định dạng ảnh JPG, PNG hoặc WebP.");
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && !originalFilename.isBlank()) {
            int dotIndex = originalFilename.lastIndexOf('.');
            String origExt = dotIndex >= 0 ? originalFilename.substring(dotIndex).toLowerCase(Locale.ROOT) : "";
            if (!ALLOWED_LEGACY_EXTENSIONS.contains(origExt)) {
                throw new BusinessRuleException("Phần mở rộng tệp không hợp lệ. Chỉ chấp nhận .jpg, .jpeg, .png hoặc .webp.");
            }
        }

        Path rootUploadPath = getRootUploadPath();
        String safeFolder = subFolder.replaceAll("[^a-zA-Z0-9_-]", "");
        Path targetDir = rootUploadPath.resolve(safeFolder).normalize();
        if (!targetDir.startsWith(rootUploadPath)) {
            throw new BusinessRuleException("Thư mục lưu trữ không hợp lệ.");
        }

        String filename = UUID.randomUUID() + extension;
        Path targetFile = targetDir.resolve(filename).normalize();
        if (!targetFile.startsWith(targetDir)) {
            throw new BusinessRuleException("Tên tệp không hợp lệ.");
        }

        try {
            Files.createDirectories(targetDir);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BusinessRuleException("Không thể lưu tệp ảnh. Vui lòng thử lại.");
        }

        return "/uploads/" + safeFolder + "/" + filename;
    }

    public Path getRootUploadPath() {
        String uploadDir = properties.getUploadDir();
        if (uploadDir == null || uploadDir.isBlank()) {
            uploadDir = "uploads";
        }
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private Path resolvePrivateRootDirectory() {
        String configured = properties.getPrivateDir();
        if (configured == null || configured.isBlank()) {
            configured = "uploads-private";
        }
        return Paths.get(configured).toAbsolutePath().normalize();
    }

    private Path resolveSafePath(Path root, String objectKey) {
        validateObjectKey(objectKey);
        Path resolved = root.resolve(objectKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new BusinessRuleException("Đường dẫn tệp không hợp lệ (nghi ngờ Path Traversal).");
        }
        return resolved;
    }

    private void validateObjectKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new BusinessRuleException("Mã định danh tệp không hợp lệ.");
        }
        if (objectKey.contains("..") || objectKey.contains("\\") || objectKey.startsWith("/") || objectKey.contains("\0")) {
            throw new BusinessRuleException("Đường dẫn tệp không hợp lệ (nghi ngờ Path Traversal).");
        }
    }

    private String sanitizePrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            return "general";
        }
        String cleaned = prefix.trim().replaceAll("^/+|/+$", "");
        if (cleaned.contains("..") || !SAFE_PREFIX_PATTERN.matcher(cleaned).matches()) {
            throw new BusinessRuleException("Thư mục lưu trữ không hợp lệ.");
        }
        return cleaned;
    }

    private String sanitizeExtension(String ext) {
        if (ext == null || ext.isBlank()) {
            throw new BusinessRuleException("Phần mở rộng tệp không hợp lệ.");
        }
        String cleaned = ext.trim().toLowerCase();
        if (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        if (!SAFE_EXT_PATTERN.matcher(cleaned).matches()) {
            throw new BusinessRuleException("Phần mở rộng tệp không được hỗ trợ.");
        }
        return cleaned;
    }
}
