package com.dawn.identity.controller;

import com.dawn.common.core.security.JwtKeyProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Standard RFC 8615 JWKS endpoint exposing active & verify-only RS256 public keys.
 * Excluded from the {@code /api/v1} prefix in {@code WebConfig}.
 */
@RestController
@RequiredArgsConstructor
public class JwksController {

    private final JwtKeyProvider jwtKeyProvider;

    @GetMapping("/.well-known/jwks.json")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic())
                .body(Map.of("keys", jwtKeyProvider.publicJwks()));
    }
}
