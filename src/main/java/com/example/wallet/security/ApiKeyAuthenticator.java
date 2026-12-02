package com.example.wallet.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Checks a presented API key against the configured keys in constant time.
 *
 * <p>Both sides are hashed with SHA-256 first, so the compared values always have the same length
 * (a plain comparison would leak the key length), and {@link MessageDigest#isEqual} compares them in
 * constant time. Every configured key is always checked, with no early exit, so response time does not
 * reveal which key matched or how much of a guess was right.
 */
@Component
public class ApiKeyAuthenticator {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthenticator.class);
    private static final int CLIENT_ID_HEX_CHARS = 12;

    private final List<byte[]> configuredDigests;

    public ApiKeyAuthenticator(SecurityProperties properties) {
        this.configuredDigests = properties.apiKeys().stream().map(ApiKeyAuthenticator::sha256).toList();
        if (configuredDigests.isEmpty()) {
            log.warn("No API keys configured (WALLET_API_KEYS is empty): every /api request will be rejected");
        } else {
            log.info("{} API key(s) configured", configuredDigests.size());
        }
    }

    /**
     * @return a short, non-reversible client id derived from the matching key (used to scope idempotency
     *         keys per client and for logs), or empty if the key is missing or wrong
     */
    public Optional<String> authenticate(String presentedKey) {
        if (presentedKey == null || presentedKey.isEmpty()) {
            return Optional.empty();
        }
        byte[] presented = sha256(presentedKey);
        byte[] matched = null;
        for (byte[] candidate : configuredDigests) {
            if (MessageDigest.isEqual(candidate, presented)) {
                matched = candidate;   // deliberately no break: keep timing independent of the match position
            }
        }
        return Optional.ofNullable(matched).map(d -> HexFormat.of().formatHex(d).substring(0, CLIENT_ID_HEX_CHARS));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
