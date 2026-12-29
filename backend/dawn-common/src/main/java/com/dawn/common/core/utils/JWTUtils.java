package com.dawn.common.core.utils;

import com.dawn.common.core.security.JwtKeyProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParserBuilder;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import javax.crypto.SecretKey;
import java.security.Key;
import java.security.PublicKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
public class JWTUtils {

    private final Clock clock;
    private final ObjectProvider<JwtKeyProvider> jwtKeyProvider;

    @Value("${dawn.app.jwtSecret:}")
    private String jwtSecret;

    @Value("${dawn.app.jwtExpirationsMs:900000}")
    private long jwtExpirations;

    @Value("${dawn.app.jwtRefreshExpirationsMs:604800000}")
    private long refreshTokenExpirations;

    @Value("${dawn.app.jwtIssuer:cineplex}")
    private String issuer;

    @Value("${dawn.app.jwtAudience:cineplex-api}")
    private String audience;

    @Value("${dawn.app.jwtCookieName:jwt}")
    private String jwtCookie;

    @Value("${dawn.app.jwtRefreshCookieName:jwt-refresh}")
    private String jwtRefreshCookie;

    @Value("${dawn.app.cookie-secure:true}")
    private boolean cookieSecure;

    public JWTUtils(Clock clock, ObjectProvider<JwtKeyProvider> jwtKeyProvider) {
        this.clock = clock;
        this.jwtKeyProvider = jwtKeyProvider;
    }

    public ResponseCookie generateJwtRefreshCookie(String refreshToken) {
        return generateCookie(jwtRefreshCookie, refreshToken, "/api/v1/auth/refresh-token");
    }

    public ResponseCookie clearJwtRefreshCookie() {
        return ResponseCookie
                .from(jwtRefreshCookie, "")
                .path("/api/v1/auth/refresh-token")
                .maxAge(0)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .build();
    }

    public Claims parseClaims(String token) {
        return buildParser()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String getUserNameFromToken(String token) {
        return parseClaims(token).getSubject();
    }

    public Long getUserIdFromToken(String token) {
        Object uid = parseClaims(token).get("uid");
        if (uid instanceof Number n) {
            return n.longValue();
        }
        if (uid instanceof String s) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public Instant getIssuedAtFromToken(String token) {
        Date iat = parseClaims(token).getIssuedAt();
        return iat == null ? null : iat.toInstant();
    }

    public List<String> getRolesFromToken(String token) {
        Claims claims = parseClaims(token);
        Object rolesClaim = claims.get("roles");
        if (!(rolesClaim instanceof List<?> roles)
                || roles.stream().anyMatch(role -> !(role instanceof String))) {
            throw new IllegalArgumentException("JWT roles claim must be a list of strings");
        }
        return roles.stream().map(String.class::cast).toList();
    }

    public String generateToken(String username, String email, List<String> roles) {
        return generateToken(null, username, email, roles);
    }

    public String generateToken(Long userId, String username, String email, List<String> roles) {
        Instant now = clock.instant();
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience().add(audience).and()
                .subject(username)
                .issuedAt(Date.from(now))
                .claim("email", email)
                .claim("roles", roles)
                .expiration(Date.from(now.plusMillis(jwtExpirations)));
        if (userId != null) {
            builder.claim("uid", userId);
        }
        JwtKeyProvider keyProvider = jwtKeyProvider != null ? jwtKeyProvider.getIfAvailable() : null;
        if (keyProvider != null) {
            builder.header().keyId(keyProvider.activeKid()).and();
            builder.signWith(keyProvider.activePrivateKey(), Jwts.SIG.RS256);
        } else {
            builder.signWith(key());
        }
        return builder.compact();
    }

    public String generateToken(String username) {
        return generateToken(null, username, null, List.of());
    }

    public SecretKey key() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
    }

    public boolean validateToken(String authToken) {
        try {
            buildParser().parseSignedClaims(authToken);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Token validation failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private io.jsonwebtoken.JwtParser buildParser() {
        JwtParserBuilder builder = Jwts.parser()
                .clock(() -> Date.from(clock.instant()))
                .requireIssuer(issuer)
                .requireAudience(audience);

        JwtKeyProvider keyProvider = jwtKeyProvider != null ? jwtKeyProvider.getIfAvailable() : null;
        if (keyProvider != null) {
            builder.keyLocator(new LocatorAdapter<>() {
                @Override
                protected Key locate(JwsHeader header) {
                    String kid = header.getKeyId();
                    if (kid != null) {
                        PublicKey pk = keyProvider.verificationKey(kid);
                        if (pk != null) {
                            return pk;
                        }
                    }
                    throw new JwtException("Unknown JWT signing key id");
                }
            });
        } else {
            builder.verifyWith(key());
        }
        return builder.build();
    }

    private ResponseCookie generateCookie(String name, String value, String path) {
        return ResponseCookie
                .from(name, value)
                .path(path)
                .maxAge(Math.max(0L, refreshTokenExpirations / 1000L))
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Strict")
                .build();
    }

    private String getCookieByName(HttpServletRequest req, String name) {
        Cookie cookie = WebUtils.getCookie(req, name);
        return cookie != null ? cookie.getValue() : null;
    }
}
