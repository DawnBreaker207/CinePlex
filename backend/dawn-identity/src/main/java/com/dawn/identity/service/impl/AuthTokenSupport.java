package com.dawn.identity.service.impl;

import com.dawn.common.core.utils.JWTUtils;
import com.dawn.common.infra.security.TokenRevocationService;
import com.dawn.common.infra.web.ClientIps;
import com.dawn.identity.model.RefreshToken;
import com.dawn.identity.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

@Component
@RequiredArgsConstructor
public class AuthTokenSupport {

    private final JWTUtils jWTUtils;
    private final RefreshTokenService refreshTokenService;
    private final TokenRevocationService tokenRevocationService;

    String generateToken(Long userId, String username, String email, List<String> roles) {
        return jWTUtils.generateToken(userId, username, email, roles);
    }

    RefreshToken createRefreshTokenWithMeta(Long userId) {
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(userId);
        recordCurrentSessionMeta(refreshToken.getId());
        return refreshToken;
    }

    RefreshToken rotateRefreshTokenWithMeta(String rawToken) {
        RefreshToken rotated = refreshTokenService.rotateRefreshToken(rawToken);
        recordCurrentSessionMeta(rotated.getId());
        return rotated;
    }

    void revokeAllSessions(Long userId) {
        refreshTokenService.revokeAllForUser(userId);
        tokenRevocationService.revokeUser(userId);
    }

    private void recordCurrentSessionMeta(Long tokenId) {
        if (tokenId == null) {
            return;
        }
        String userAgent = null;
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            userAgent = sra.getRequest().getHeader("User-Agent");
        }
        refreshTokenService.recordSessionMeta(tokenId, userAgent, ClientIps.currentRequestIp());
    }
}
