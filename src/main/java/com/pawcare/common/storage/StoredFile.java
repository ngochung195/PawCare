package com.pawcare.common.storage;

public record StoredFile(
        StorageProvider provider,
        String objectKey,
        long fileSize
) {
}
