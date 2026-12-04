package com.pawcare.common.storage;

public record StoreFileRequest(
        String namespacePrefix,
        String fileExtension,
        String contentType,
        byte[] content
) {
}
