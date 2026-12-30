package com.dawn.common.infra.web;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates outbound URLs against SSRF targets (loopback, RFC1918 private, link-local,
 * cloud metadata endpoints, multicast, and non-HTTP(S) schemes).
 */
public final class SsrfValidator {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");
    private static final Set<String> BLOCKED_HOSTS = Set.of(
            "localhost",
            "metadata.google.internal",
            "metadata"
    );

    private SsrfValidator() {
    }

    public static boolean isSafeExternalUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
            return false;
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return false;
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (BLOCKED_HOSTS.contains(normalizedHost) || normalizedHost.endsWith(".local") || normalizedHost.endsWith(".internal")) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return false;
            }
            for (InetAddress address : addresses) {
                if (isBlockedAddress(address)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    public static void assertSafeExternalUrl(String rawUrl) {
        if (!isSafeExternalUrl(rawUrl)) {
            throw new IllegalArgumentException("Blocked unsafe external URL");
        }
    }

    static boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16 (link-local/metadata), 192.0.0.0/24, 198.18.0.0/15
            if (b0 == 0) return true;
            if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;
            if (b0 == 169 && b1 == 254) return true;
            if (b0 == 192 && b1 == 0 && (bytes[2] & 0xFF) == 0) return true;
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;
        }
        if (address instanceof Inet6Address && (bytes[0] & 0xFE) == 0xFC) {
            // fc00::/7 unique local IPv6
            return true;
        }
        return false;
    }
}
