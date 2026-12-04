package com.pawcare.common.storage;

import com.pawcare.common.exception.BusinessRuleException;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves the active {@link FileStorageService} from configuration and routes historical
 * reads/deletes to the exact {@link StorageProvider} recorded on each stored asset.
 */
@Service
public class FileStorageRegistry {

    private final StorageProperties properties;
    private final Map<StorageProvider, FileStorageService> providers = new EnumMap<>(StorageProvider.class);

    public FileStorageRegistry(StorageProperties properties, List<FileStorageService> storageServices) {
        this.properties = properties;
        for (FileStorageService svc : storageServices) {
            providers.put(svc.provider(), svc);
        }
    }

    public FileStorageService activeStorage() {
        return resolve(properties.getProvider());
    }

    public FileStorageService resolve(StorageProvider provider) {
        StorageProvider target = provider != null ? provider : StorageProvider.LOCAL;
        FileStorageService service = providers.get(target);
        if (service == null) {
            throw new BusinessRuleException(
                    "Nhà cung cấp lưu trữ " + target + " chưa được cấu hình trên hệ thống."
            );
        }
        return service;
    }
}
