package com.dawn.common.infra.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Local filesystem {@link FileStoragePort} adapter used in local/dev profiles.
 */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
@Slf4j
public class LocalFileStorageAdapter implements FileStoragePort {

    private final Path baseDir;
    private final String publicBaseUrl;

    public LocalFileStorageAdapter(
            @Value("${app.storage.local.dir:./uploads}") String dir,
            @Value("${app.storage.public-base-url:/uploads}") String publicBaseUrl) {
        this.baseDir = Path.of(dir).toAbsolutePath().normalize();
        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
                : publicBaseUrl;
    }

    @Override
    public String upload(String key, byte[] content, String contentType) {
        Path target = resolveSafe(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return publicBaseUrl + "/" + sanitizeKey(key);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store local file: " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        if (FileStoragePort.isExternalUrl(key)) {
            return;
        }
        Path target = resolveSafe(key);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("Failed deleting local file {}", key, e);
        }
    }

    @Override
    public String presignedUrl(String key, Duration ttl) {
        if (FileStoragePort.isExternalUrl(key)) {
            return key;
        }
        return publicBaseUrl + "/" + sanitizeKey(key);
    }

    private Path resolveSafe(String key) {
        String safeKey = sanitizeKey(key);
        Path target = baseDir.resolve(safeKey).normalize();
        if (!target.startsWith(baseDir)) {
            throw new IllegalArgumentException("Invalid storage key path traversal attempt");
        }
        return target;
    }

    private String sanitizeKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Storage key must not be blank");
        }
        String cleaned = key.replace('\\', '/');
        while (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1);
        }
        if (cleaned.contains("..")) {
            throw new IllegalArgumentException("Storage key must not contain '..'");
        }
        return cleaned;
    }
}
