package com.jobplatform.service;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {

    /** Public storage, served under /uploads/**. Not for CVs. */
    String store(MultipartFile file, String subDirectory);

    /** Private storage for CVs. Returns an opaque key such as "cv/<uuid>.pdf"; never a URL. */
    String storePrivateCv(MultipartFile file);

    /** Loads a private file by key. Throws ResourceNotFoundException when absent or the key is invalid. */
    Resource loadPrivate(String key);
}
