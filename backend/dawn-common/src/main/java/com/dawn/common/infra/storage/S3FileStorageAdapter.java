package com.dawn.common.infra.storage;

import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * Dependency-free S3 / SeaweedFS {@link FileStoragePort} adapter using AWS SigV4
 * protected by Resilience4j CircuitBreaker and Bulkhead ({@code storage}).
 */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3")
@Slf4j
public class S3FileStorageAdapter implements FileStoragePort {

    private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final HttpClient httpClient;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final BulkheadRegistry bulkheadRegistry;
    private final Clock clock;
    private final String endpoint;
    private final String bucket;
    private final String region;
    private final String accessKey;
    private final String secretKey;
    private final String publicBaseUrl;

    public S3FileStorageAdapter(
            CircuitBreakerRegistry circuitBreakerRegistry,
            BulkheadRegistry bulkheadRegistry,
            Clock clock,
            @Value("${app.storage.s3.endpoint:http://localhost:8333}") String endpoint,
            @Value("${app.storage.s3.bucket:cineplex-media}") String bucket,
            @Value("${app.storage.s3.region:us-east-1}") String region,
            @Value("${app.storage.s3.access-key:}") String accessKey,
            @Value("${app.storage.s3.secret-key:}") String secretKey,
            @Value("${app.storage.public-base-url:}") String publicBaseUrl) {
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.bulkheadRegistry = bulkheadRegistry;
        this.clock = clock;
        this.endpoint = stripTrailingSlash(endpoint);
        this.bucket = bucket;
        this.region = region;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.publicBaseUrl = (publicBaseUrl == null || publicBaseUrl.isBlank())
                ? this.endpoint + "/" + bucket
                : stripTrailingSlash(publicBaseUrl);
    }

    @Override
    public String upload(String key, byte[] content, String contentType) {
        String safeKey = normalizeKey(key);
        var cb = circuitBreakerRegistry.circuitBreaker("storage");
        var bh = bulkheadRegistry.bulkhead("storage");
        return bh.executeSupplier(cb.decorateSupplier(() -> doPut(safeKey, content, contentType)));
    }

    @Override
    public void delete(String key) {
        if (FileStoragePort.isExternalUrl(key)) {
            return;
        }
        String safeKey = normalizeKey(key);
        var cb = circuitBreakerRegistry.circuitBreaker("storage");
        var bh = bulkheadRegistry.bulkhead("storage");
        bh.executeRunnable(cb.decorateRunnable(() -> doDelete(safeKey)));
    }

    @Override
    public String presignedUrl(String key, Duration ttl) {
        if (FileStoragePort.isExternalUrl(key)) {
            return key;
        }
        String safeKey = normalizeKey(key);
        long expires = Math.max(60L, Math.min(604_800L, ttl.toSeconds()));
        var now = clock.instant();
        String amzDate = AMZ_DATE.format(now);
        String dateStamp = DATE_STAMP.format(now);
        String credential = accessKey + "/" + dateStamp + "/" + region + "/s3/aws4_request";
        URI endpointUri = URI.create(endpoint);
        String host = endpointUri.getRawAuthority();
        String canonicalUri = "/" + bucket + "/" + safeKey;
        String canonicalQuery = "X-Amz-Algorithm=AWS4-HMAC-SHA256"
                + "&X-Amz-Credential=" + urlEncode(credential)
                + "&X-Amz-Date=" + amzDate
                + "&X-Amz-Expires=" + expires
                + "&X-Amz-SignedHeaders=host";
        String canonicalRequest = "GET\n" + canonicalUri + "\n" + canonicalQuery + "\nhost:" + host + "\n\nhost\nUNSIGNED-PAYLOAD";
        String scope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n" + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        String signature = HexFormat.of().formatHex(hmacSha256(signingKey(dateStamp), stringToSign));
        return publicBaseUrl + "/" + safeKey + "?" + canonicalQuery + "&X-Amz-Signature=" + signature;
    }

    private String doPut(String safeKey, byte[] content, String contentType) {
        try {
            String target = endpoint + "/" + bucket + "/" + safeKey;
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(target))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", contentType == null ? "application/octet-stream" : contentType)
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(content));
            signHeaderRequest(req, "PUT", "/" + bucket + "/" + safeKey, content);
            HttpResponse<Void> res = httpClient.send(req.build(), HttpResponse.BodyHandlers.discarding());
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                throw new IllegalStateException("S3 PUT failed with HTTP " + res.statusCode());
            }
            return publicBaseUrl + "/" + safeKey;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("S3 upload failed for key " + safeKey, e);
        }
    }

    private void doDelete(String safeKey) {
        try {
            String target = endpoint + "/" + bucket + "/" + safeKey;
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(target))
                    .timeout(Duration.ofSeconds(10))
                    .DELETE();
            signHeaderRequest(req, "DELETE", "/" + bucket + "/" + safeKey, new byte[0]);
            HttpResponse<Void> res = httpClient.send(req.build(), HttpResponse.BodyHandlers.discarding());
            if (res.statusCode() >= 400 && res.statusCode() != 404) {
                log.warn("S3 DELETE returned HTTP {} for {}", res.statusCode(), safeKey);
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("S3 delete failed for key " + safeKey, e);
        }
    }

    private void signHeaderRequest(HttpRequest.Builder req, String method, String canonicalUri, byte[] body) {
        var now = clock.instant();
        String amzDate = AMZ_DATE.format(now);
        String dateStamp = DATE_STAMP.format(now);
        String payloadHash = sha256Hex(body);
        String host = URI.create(endpoint).getRawAuthority();
        String canonicalHeaders = "host:" + host + "\nx-amz-content-sha256:" + payloadHash + "\nx-amz-date:" + amzDate + "\n";
        String signedHeaders = "host;x-amz-content-sha256;x-amz-date";
        String canonicalRequest = method + "\n" + canonicalUri + "\n\n" + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;
        String scope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n" + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        String signature = HexFormat.of().formatHex(hmacSha256(signingKey(dateStamp), stringToSign));
        req.header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + scope
                        + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature);
    }

    private byte[] signingKey(String dateStamp) {
        byte[] kDate = hmacSha256(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, "s3");
        return hmacSha256(kService, "aws4_request");
    }

    private static byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("S3 key must not be blank");
        }
        String cleaned = key.replace('\\', '/');
        while (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1);
        }
        if (cleaned.contains("..")) {
            throw new IllegalArgumentException("S3 key must not contain '..'");
        }
        return cleaned;
    }

    private static String stripTrailingSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
