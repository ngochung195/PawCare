package com.pawcare.common.storage;

import com.pawcare.common.exception.BusinessRuleException;
import org.springframework.beans.factory.annotation.Value;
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

@Service
public class LocalFileStorageService {

    private static final long MAX_IMAGE_SIZE_BYTES = 2L * 1024 * 1024; // 2MB
    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp");

    private final Path rootUploadPath;

    public LocalFileStorageService(@Value("${pawcare.storage.upload-dir:uploads}") String uploadDir) {
        this.rootUploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public String storeImage(MultipartFile file, String subFolder) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Vui lòng chọn tệp ảnh hợp lệ.");
        }
        if (file.getSize() > MAX_IMAGE_SIZE_BYTES) {
            throw new BusinessRuleException("Ảnh tải lên vượt quá dung lượng tối đa 2MB.");
        }

        String contentType = file.getContentType();
        String extension = contentType == null ? null : ALLOWED_CONTENT_TYPES.get(contentType.toLowerCase(Locale.ROOT));
        if (extension == null) {
            throw new BusinessRuleException("Chỉ hỗ trợ định dạng ảnh JPG, PNG hoặc WebP.");
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && !originalFilename.isBlank()) {
            int dotIndex = originalFilename.lastIndexOf('.');
            String origExt = dotIndex >= 0 ? originalFilename.substring(dotIndex).toLowerCase(Locale.ROOT) : "";
            if (!ALLOWED_EXTENSIONS.contains(origExt)) {
                throw new BusinessRuleException("Phần mở rộng tệp không hợp lệ. Chỉ chấp nhận .jpg, .jpeg, .png hoặc .webp.");
            }
        }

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
        return rootUploadPath;
    }
}
