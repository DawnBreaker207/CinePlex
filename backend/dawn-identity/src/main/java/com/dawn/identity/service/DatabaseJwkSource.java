package com.dawn.identity.service;

import com.dawn.common.core.crypto.SecretEnvelope;
import com.dawn.common.core.security.JwtKeyProvider;
import com.dawn.identity.model.JwkKey;
import com.dawn.identity.repository.JwkKeyRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Database-backed RS256 JWK store with AES-256-GCM encrypted private keys
 * and zero-downtime key rotation (ACTIVE -> VERIFY_ONLY).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseJwkSource implements JwtKeyProvider {

    private static final int RSA_KEY_SIZE = 2048;

    private final JwkKeyRepository jwkKeyRepository;
    private final SecretEnvelope secretEnvelope;
    private final Clock clock;

    private volatile String activeKid;
    private volatile PrivateKey activePrivateKey;
    private final Map<String, PublicKey> verificationKeys = new ConcurrentHashMap<>();
    private volatile List<Map<String, Object>> cachedPublicJwks = List.of();

    @PostConstruct
    void init() {
        reloadOrCreateInitialKey();
    }

    @Transactional
    public void reloadOrCreateInitialKey() {
        List<JwkKey> usable = jwkKeyRepository.findByStatusInOrderByIdDesc(
                List.of(JwkKey.STATUS_ACTIVE, JwkKey.STATUS_VERIFY_ONLY));
        if (usable.stream().noneMatch(k -> JwkKey.STATUS_ACTIVE.equals(k.getStatus()))) {
            rotateKeyInternal();
            usable = jwkKeyRepository.findByStatusInOrderByIdDesc(
                    List.of(JwkKey.STATUS_ACTIVE, JwkKey.STATUS_VERIFY_ONLY));
        }
        rebuildCache(usable);
    }

    @Transactional
    public String rotateKey() {
        String newKid = rotateKeyInternal();
        List<JwkKey> usable = jwkKeyRepository.findByStatusInOrderByIdDesc(
                List.of(JwkKey.STATUS_ACTIVE, JwkKey.STATUS_VERIFY_ONLY));
        rebuildCache(usable);
        log.info("Rotated RS256 JWK signing key; new active kid={}", newKid);
        return newKid;
    }

    @Override
    public String activeKid() {
        if (activeKid == null) {
            reloadOrCreateInitialKey();
        }
        return activeKid;
    }

    @Override
    public PrivateKey activePrivateKey() {
        if (activePrivateKey == null) {
            reloadOrCreateInitialKey();
        }
        return activePrivateKey;
    }

    @Override
    public PublicKey verificationKey(String kid) {
        PublicKey pk = verificationKeys.get(kid);
        if (pk != null) {
            return pk;
        }
        // Reload once in case another node rotated the key.
        List<JwkKey> usable = jwkKeyRepository.findByStatusInOrderByIdDesc(
                List.of(JwkKey.STATUS_ACTIVE, JwkKey.STATUS_VERIFY_ONLY));
        rebuildCache(usable);
        return verificationKeys.get(kid);
    }

    @Override
    public List<Map<String, Object>> publicJwks() {
        return cachedPublicJwks;
    }

    private String rotateKeyInternal() {
        Instant now = clock.instant();
        List<JwkKey> currentActive = jwkKeyRepository.findByStatus(JwkKey.STATUS_ACTIVE);
        for (JwkKey oldKey : currentActive) {
            oldKey.setStatus(JwkKey.STATUS_VERIFY_ONLY);
            oldKey.setRotatedAt(now);
            jwkKeyRepository.save(oldKey);
        }
        KeyPair pair = generateRsaKeyPair();
        String kid = "rsa-" + now.getEpochSecond() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String publicBase64 = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        String privateBase64 = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());

        jwkKeyRepository.save(JwkKey.builder()
                .kid(kid)
                .algorithm("RS256")
                .publicKeyPem(publicBase64)
                .privateKeyEncrypted(secretEnvelope.encrypt(privateBase64))
                .status(JwkKey.STATUS_ACTIVE)
                .createdAt(now)
                .build());
        return kid;
    }

    private void rebuildCache(List<JwkKey> usable) {
        Map<String, PublicKey> newPublicMap = new ConcurrentHashMap<>();
        List<Map<String, Object>> jwks = new ArrayList<>();
        String newActiveKid = null;
        PrivateKey newActivePrivate = null;

        for (JwkKey key : usable) {
            RSAPublicKey pub = decodePublicKey(key.getPublicKeyPem());
            newPublicMap.put(key.getKid(), pub);
            jwks.add(toJwkMap(key.getKid(), pub));
            if (newActiveKid == null && JwkKey.STATUS_ACTIVE.equals(key.getStatus())) {
                newActiveKid = key.getKid();
                newActivePrivate = decodePrivateKey(secretEnvelope.decrypt(key.getPrivateKeyEncrypted()));
            }
        }
        verificationKeys.clear();
        verificationKeys.putAll(newPublicMap);
        cachedPublicJwks = Collections.unmodifiableList(jwks);
        activeKid = newActiveKid;
        activePrivateKey = newActivePrivate;
    }

    private KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(RSA_KEY_SIZE, new SecureRandom());
            return kpg.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to generate RSA keypair for RS256 JWKS", e);
        }
    }

    private RSAPublicKey decodePublicKey(String base64Der) {
        try {
            byte[] der = Base64.getDecoder().decode(base64Der);
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to decode RSA public key", e);
        }
    }

    private PrivateKey decodePrivateKey(String base64Der) {
        try {
            byte[] der = Base64.getDecoder().decode(base64Der);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to decode RSA private key", e);
        }
    }

    private Map<String, Object> toJwkMap(String kid, RSAPublicKey pub) {
        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "RSA");
        jwk.put("use", "sig");
        jwk.put("alg", "RS256");
        jwk.put("kid", kid);
        jwk.put("n", base64UrlUnsigned(pub.getModulus()));
        jwk.put("e", base64UrlUnsigned(pub.getPublicExponent()));
        return jwk;
    }

    private String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
