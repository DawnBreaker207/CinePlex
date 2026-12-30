package com.dawn.common.infra.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Spoof-resistant client IP resolver. Only trusts X-Forwarded-For / X-Real-IP when the
 * direct socket peer matches configured trusted proxy addresses.
 */
@Component
public class ClientIps {

    private static final Set<String> DEFAULT_TRUSTED_PROXIES = Set.of(
            "127.0.0.1",
            "::1",
            "0:0:0:0:0:0:0:1"
    );

    private static volatile Set<String> trustedProxies = DEFAULT_TRUSTED_PROXIES;

    public ClientIps(@Value("${app.security.trusted-proxies:127.0.0.1,::1}") String configured) {
        if (configured != null && !configured.isBlank()) {
            trustedProxies = Arrays.stream(configured.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toUnmodifiableSet());
        }
    }

    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String remoteAddr = normalizeIp(request.getRemoteAddr());
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String first = xff.split(",")[0].trim();
            if (isValidIpLiteral(first)) {
                return first;
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank() && isValidIpLiteral(realIp.trim())) {
            return realIp.trim();
        }
        return remoteAddr;
    }

    public static String currentRequestIp() {
        try {
            var attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes sra) {
                return resolve(sra.getRequest());
            }
            return "";
        } catch (IllegalStateException | ClassCastException e) {
            return "";
        }
    }

    private static boolean isTrustedProxy(String remoteAddr) {
        if (remoteAddr.isEmpty()) {
            return false;
        }
        if (trustedProxies.contains(remoteAddr)) {
            return true;
        }
        // Handle IPv6 loopback alias and CIDR /8 /12 /16 /24 prefixes
        for (String entry : trustedProxies) {
            if (entry.contains("/") && matchesCidr(remoteAddr, entry)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesCidr(String ip, String cidr) {
        try {
            String[] parts = cidr.split("/");
            if (parts.length != 2) {
                return false;
            }
            byte[] addrBytes = InetAddress.getByName(ip).getAddress();
            byte[] netBytes = InetAddress.getByName(parts[0].trim()).getAddress();
            if (addrBytes.length != netBytes.length) {
                return false;
            }
            int prefixLen = Integer.parseInt(parts[1].trim());
            int fullBytes = prefixLen / 8;
            int remBits = prefixLen % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (addrBytes[i] != netBytes[i]) {
                    return false;
                }
            }
            if (remBits > 0 && fullBytes < addrBytes.length) {
                int mask = (0xFF << (8 - remBits)) & 0xFF;
                if ((addrBytes[fullBytes] & mask) != (netBytes[fullBytes] & mask)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException | NumberFormatException e) {
            return false;
        }
    }

    private static String normalizeIp(String ip) {
        if (ip == null) {
            return "";
        }
        String trimmed = ip.trim();
        if ("0:0:0:0:0:0:0:1".equals(trimmed)) {
            return "::1";
        }
        return trimmed;
    }

    private static boolean isValidIpLiteral(String candidate) {
        if (candidate == null || candidate.isBlank() || candidate.length() > 45) {
            return false;
        }
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            boolean ok = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F')
                    || c == '.' || c == ':';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
