package com.pawcare.common.storage;

public record LoadedFile(
        String objectKey,
        byte[] content
) {
}
