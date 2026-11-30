package com.pawcare.common.storage;

import com.pawcare.common.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldStoreValidPngImageAndReturnPublicUrl() {
        LocalFileStorageService storageService = new LocalFileStorageService(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "avatarFile",
                "pet-owner.png",
                "image/png",
                new byte[]{1, 2, 3, 4}
        );

        String url = storageService.storeImage(file, "avatars");

        assertThat(url).startsWith("/uploads/avatars/").endsWith(".png");
        String filename = url.substring("/uploads/avatars/".length());
        assertThat(Files.exists(tempDir.resolve("avatars").resolve(filename))).isTrue();
    }

    @Test
    void shouldRejectUnsupportedFileType() {
        LocalFileStorageService storageService = new LocalFileStorageService(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "avatarFile",
                "malware.exe",
                "application/octet-stream",
                new byte[]{1, 2, 3}
        );

        assertThatThrownBy(() -> storageService.storeImage(file, "avatars"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void shouldRejectOversizeImage() {
        LocalFileStorageService storageService = new LocalFileStorageService(tempDir.toString());
        byte[] oversize = new byte[(2 * 1024 * 1024) + 1];
        MockMultipartFile file = new MockMultipartFile(
                "avatarFile",
                "huge.jpg",
                "image/jpeg",
                oversize
        );

        assertThatThrownBy(() -> storageService.storeImage(file, "avatars"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void shouldRejectSpoofedMimeWithExecutableExtension() {
        LocalFileStorageService storageService = new LocalFileStorageService(tempDir.toString());
        MockMultipartFile spoofed = new MockMultipartFile(
                "avatarFile",
                "payload.exe",
                "image/png",
                new byte[]{1, 2, 3, 4}
        );

        assertThatThrownBy(() -> storageService.storeImage(spoofed, "pets"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
