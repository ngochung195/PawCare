package com.pawcare.common.storage;

/**
 * Storage-provider agnostic abstraction for PawCare file storage.
 * Concrete providers (LOCAL, CLOUDINARY, S3) implement this contract so business modules
 * remain completely decoupled from the underlying storage vendor.
 */
public interface FileStorageService {

    StorageProvider provider();

    StoredFile store(StoreFileRequest request);

    LoadedFile load(String objectKey);

    void delete(String objectKey);

    /**
     * Resolves a provider-specific access URL (e.g. signed URL for Cloud providers,
     * or protected internal path marker for LOCAL private storage).
     */
    String resolveUrl(String objectKey);
}
