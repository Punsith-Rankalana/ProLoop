package com.jobplatform.service.impl;

import com.jobplatform.exception.FileStorageException;
import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.service.FileStorageService;
import com.jobplatform.storage.CvFileRules;
import com.jobplatform.storage.PrivateFileStore;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.UUID;

@Service
public class LocalFileStorageServiceImpl implements FileStorageService {

    private final Path baseDirectory;
    private final PrivateFileStore privateStore;

    public LocalFileStorageServiceImpl(
            @Value("${app.file-storage.upload-dir}") String uploadDir,
            @Value("${app.file-storage.private-dir:./private-uploads}") String privateDir) {
        this.baseDirectory = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.privateStore = new PrivateFileStore(Paths.get(privateDir));
        if (privateStore.root().startsWith(baseDirectory) || baseDirectory.startsWith(privateStore.root())) {
            throw new IllegalStateException("app.file-storage.private-dir must not be inside the public upload dir");
        }
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(baseDirectory);
            Files.createDirectories(privateStore.root());
        } catch (IOException e) {
            throw new FileStorageException("Could not create upload directories", e);
        }
    }

    public PrivateFileStore privateStore() {
        return privateStore;
    }

    public Path publicBaseDirectory() {
        return baseDirectory;
    }

    @Override
    public String store(MultipartFile file, String subDirectory) {
        if (file == null || file.isEmpty()) {
            throw new FileStorageException("Cannot store empty file");
        }
        if ("cv".equalsIgnoreCase(subDirectory)) {
            throw new FileStorageException("CV files must use private storage");
        }

        String originalFilename = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload");

        String extension = "";
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex >= 0) {
            extension = originalFilename.substring(dotIndex);
        }

        String storedFilename = UUID.randomUUID() + extension;

        try {
            Path targetDirectory = baseDirectory.resolve(subDirectory);
            Files.createDirectories(targetDirectory);
            Path targetPath = targetDirectory.resolve(storedFilename);
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new FileStorageException("Failed to store file " + storedFilename, e);
        }

        return "/uploads/" + subDirectory + "/" + storedFilename;
    }

    @Override
    public String storePrivateCv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new FileStorageException("Cannot store empty file");
        }
        String ext = CvFileRules.extensionOf(file.getOriginalFilename());
        if (!CvFileRules.isAllowedExtension(ext)) {
            throw new FileStorageException("CV must be a PDF, DOC or DOCX file");
        }
        try {
            byte[] data = file.getBytes();
            if (!CvFileRules.signatureMatches(ext, Arrays.copyOf(data, Math.min(data.length, 8)))) {
                throw new FileStorageException("The file content does not match its ." + ext + " extension");
            }
            return privateStore.store(data, "cv", ext);
        } catch (IOException e) {
            throw new FileStorageException("Failed to store CV", e);
        }
    }

    @Override
    public Resource loadPrivate(String key) {
        Path path = privateStore.resolve(key);
        if (path == null || !Files.isRegularFile(path)) {
            throw new ResourceNotFoundException("File not found");
        }
        return new FileSystemResource(path);
    }
}
