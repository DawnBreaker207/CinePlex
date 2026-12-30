package com.dawn.common.core.security;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.List;
import java.util.Map;

/**
 * Abstraction for asymmetric RS256 signing and verification keys (JWKS).
 * Implemented by {@code dawn-identity}'s database-backed encrypted key store.
 */
public interface JwtKeyProvider {

    String activeKid();

    PrivateKey activePrivateKey();

    PublicKey verificationKey(String kid);

    List<Map<String, Object>> publicJwks();
}
