package com.dawn.common.infra.storage;

import java.time.Duration;

/**
 * Provider-agnostic object storage port (Local, S3/SeaweedFS, Cloudinary).
 * External {@code https://} seed URLs (e.g., TMDB posters) are preserved untouched.
 */
public interface FileStoragePort {

    String upload(String key, byte[] content, String contentType);

    void delete(String key);

    String presignedUrl(String key, Duration ttl);

    static boolean isExternalUrl(String urlOrKey) {
        return urlOrKey != null && (urlOrKey.startsWith("http://") || urlOrKey.startsWith("https://"));
    }
}
