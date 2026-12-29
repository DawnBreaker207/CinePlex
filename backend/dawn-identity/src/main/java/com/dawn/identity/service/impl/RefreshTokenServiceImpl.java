package com.dawn.identity.service.impl;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.RefreshTokenExpiredException;
import com.dawn.common.core.exception.wrapper.RefreshTokenNotFoundException;
import com.dawn.common.core.exception.wrapper.RefreshTokenReuseException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.TokenUtils;
import com.dawn.identity.dto.response.SessionResponse;
import com.dawn.identity.model.RefreshToken;
import com.dawn.identity.model.User;
import com.dawn.identity.repository.RefreshTokenRepository;
import com.dawn.identity.repository.UserRepository;
import com.dawn.identity.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;


@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final long ROTATION_GRACE_SECONDS = 15L;

    @Value("${dawn.app.jwtRefreshExpirationsMs}")
    private Long refreshTokenDurations;

    private final RefreshTokenRepository refreshTokenRepository;

    private final UserRepository userRepository;

    private final Clock clock;

    @Override
    @Transactional
    public RefreshToken createRefreshToken(Long userId) {
        User user = userRepository
                .findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND.format()));
        // Allow concurrent sessions across tabs/devices; explicit logout, password changes,
        // user lock, and out-of-window reuse detection still revoke sessions.
        return issueToken(user);
    }

    @Override
    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public RefreshToken rotateRefreshToken(String rawPresentedToken) {
        String presentedHash = TokenUtils.hashToken(rawPresentedToken);
        RefreshToken presented = refreshTokenRepository
                .findByTokenHash(presentedHash)
                .orElseThrow(() -> new RefreshTokenNotFoundException(ErrorCode.REFRESH_TOKEN_NOT_FOUND.format()));

        if (presented.isExpired(clock)) {
            throw new RefreshTokenExpiredException(ErrorCode.REFRESH_TOKEN_EXPIRED.format());
        }

        Instant now = Instant.now(clock);
        if (presented.isRevoked()) {
            // Short grace window tolerates rapid reloads / HMR / simultaneous tab boots
            // while still detecting real token replay attacks outside the window.
            boolean withinGrace = presented.getRevokedAt() != null
                    && presented.getRevokedAt().plusSeconds(ROTATION_GRACE_SECONDS).isAfter(now);
            if (!withinGrace) {
                revokeAllForUser(presented.getUser().getId());
                throw new RefreshTokenReuseException(ErrorCode.REFRESH_TOKEN_REUSE_DETECTED.format());
            }
            return issueToken(presented.getUser());
        }

        presented.setRevokedAt(now);
        refreshTokenRepository.save(presented);

        return issueToken(presented.getUser());
    }

    @Override
    @Transactional
    public void revokeAllForUser(Long userId) {
        refreshTokenRepository.revokeAllForUser(userId, Instant.now(clock));
    }

    @Override
    @Transactional
    public void recordSessionMeta(Long tokenId, String userAgent, String ipAddress) {
        if (tokenId == null) {
            return;
        }
        String safeUa = userAgent != null && userAgent.length() > 512 ? userAgent.substring(0, 512) : userAgent;
        String safeIp = ipAddress != null && ipAddress.length() > 64 ? ipAddress.substring(0, 64) : ipAddress;
        refreshTokenRepository.updateSessionMeta(tokenId, safeUa, safeIp, Instant.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SessionResponse> listActiveSessions(Long userId, String currentRawRefreshToken) {
        String currentHash = currentRawRefreshToken != null && !currentRawRefreshToken.isBlank()
                ? TokenUtils.hashToken(currentRawRefreshToken)
                : null;
        return refreshTokenRepository.findActiveByUserId(userId, Instant.now(clock)).stream()
                .map(rt -> SessionResponse.builder()
                        .id(rt.getId())
                        .userAgent(rt.getUserAgent())
                        .ipAddress(rt.getIpAddress())
                        .createdAt(rt.getCreatedAt())
                        .lastUsedAt(rt.getLastUsedAt())
                        .expiryDate(rt.getExpiryDate())
                        .current(currentHash != null && currentHash.equals(rt.getTokenHash()))
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public boolean revokeSession(Long userId, Long sessionId) {
        return refreshTokenRepository.revokeByIdAndUserId(sessionId, userId, Instant.now(clock)) > 0;
    }

    private RefreshToken issueToken(User user) {
        String rawToken = TokenUtils.generateRefreshToken();
        RefreshToken refreshToken = RefreshToken
                .builder()
                .user(user)
                .expiryDate(Instant.now(clock).plusMillis(refreshTokenDurations))
                .tokenHash(TokenUtils.hashToken(rawToken))
                .build();
        RefreshToken saved = refreshTokenRepository.save(refreshToken);
        saved.setRawToken(rawToken);
        return saved;
    }
}
