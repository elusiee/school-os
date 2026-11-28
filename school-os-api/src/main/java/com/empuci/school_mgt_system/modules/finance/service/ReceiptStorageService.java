package com.empuci.school_mgt_system.modules.finance.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

/** Stores parent-uploaded payment proofs outside the database, per organization. */
@Service
public class ReceiptStorageService {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED = Set.of("pdf", "png", "jpg", "jpeg", "webp");

    private final Path root;

    public ReceiptStorageService(
            @Value("${app.storage.receipts-dir:${java.io.tmpdir}/school-os-receipts}") String directory) {
        this.root = Paths.get(directory).toAbsolutePath().normalize();
    }

    public String store(UUID organizationId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("A receipt file is required.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Receipt must be 5 MB or smaller.");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        int dot = original.lastIndexOf('.');
        String extension = dot < 0 ? "" : original.substring(dot + 1).toLowerCase();
        if (!ALLOWED.contains(extension)) {
            throw new IllegalArgumentException("Receipt must be a PDF or image file.");
        }
        String name = UUID.randomUUID() + "." + extension;
        Path target = root.resolve(organizationId.toString()).resolve(name).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Invalid receipt path.");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, file.getBytes());
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to store receipt.", ex);
        }
        return organizationId + "/" + name;
    }

    public byte[] load(String storedPath) {
        if (storedPath == null || !storedPath.matches("[0-9a-f-]+/[0-9a-f-]+\\.[a-z]+")) {
            throw new IllegalArgumentException("Invalid receipt reference.");
        }
        Path source = root.resolve(storedPath).normalize();
        if (!source.startsWith(root) || !Files.isRegularFile(source)) {
            throw new IllegalArgumentException("Receipt not found.");
        }
        try {
            return Files.readAllBytes(source);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read receipt.", ex);
        }
    }
}
