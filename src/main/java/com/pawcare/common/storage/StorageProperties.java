package com.pawcare.common.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "pawcare.storage")
public class StorageProperties {

    private StorageProvider provider = StorageProvider.LOCAL;
    private String uploadDir = "uploads";
    private String privateDir = "uploads-private";
    private long maxPhotoSizeBytes = 5L * 1024L * 1024L;

    public StorageProvider getProvider() {
        return provider;
    }

    public void setProvider(StorageProvider provider) {
        this.provider = provider != null ? provider : StorageProvider.LOCAL;
    }

    public String getUploadDir() {
        return uploadDir;
    }

    public void setUploadDir(String uploadDir) {
        this.uploadDir = uploadDir;
    }

    public String getPrivateDir() {
        return privateDir;
    }

    public void setPrivateDir(String privateDir) {
        this.privateDir = privateDir;
    }

    public long getMaxPhotoSizeBytes() {
        return maxPhotoSizeBytes;
    }

    public void setMaxPhotoSizeBytes(long maxPhotoSizeBytes) {
        this.maxPhotoSizeBytes = maxPhotoSizeBytes;
    }
}
