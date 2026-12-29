package com.dawn.identity.service;


import com.dawn.identity.dto.response.SessionResponse;
import com.dawn.identity.model.RefreshToken;

import java.util.List;

public interface RefreshTokenService {
    /** Returned entity's rawToken (in-memory only) goes in the cookie; only its hash is persisted. */
    RefreshToken createRefreshToken(Long userId);

    /** Rotates the presented token; if it was already rotated (reuse), revokes every session for the user. */
    RefreshToken rotateRefreshToken(String rawPresentedToken);

    void revokeAllForUser(Long userId);

    void recordSessionMeta(Long tokenId, String userAgent, String ipAddress);

    List<SessionResponse> listActiveSessions(Long userId, String currentRawRefreshToken);

    boolean revokeSession(Long userId, Long sessionId);
}
