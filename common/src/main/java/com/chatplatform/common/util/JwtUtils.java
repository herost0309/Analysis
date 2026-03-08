package com.chatplatform.common.util;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

/**
 * JWT Utility class for token generation and validation
 */
@Slf4j
public final class JwtUtils {

    private JwtUtils() {}

    /**
     * Minimum secret key length in bytes (256 bits for HS256)
     */
    private static final int MIN_SECRET_KEY_LENGTH = 32;

    /**
     * Validate secret key length
     * @param secretKey the secret key to validate
     * @throws IllegalArgumentException if the key is too short
     */
    private static void validateSecretKey(String secretKey) {
        if (secretKey == null || secretKey.trim().isEmpty()) {
            throw new IllegalArgumentException("JWT secret key cannot be null or empty");
        }
        byte[] keyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    String.format("JWT secret key must be at least %d bytes (256 bits) for HS256, but was %d bytes. " +
                            "Please configure a secure random key of at least 32 characters.",
                            MIN_SECRET_KEY_LENGTH, keyBytes.length));
        }
    }

    /**
     * Generate secure secret key (for initial setup)
     * @return a securely generated base64 encoded key
     */
    public static String generateSecureSecretKey() {
        SecretKey key = Keys.secretKeyFor(SignatureAlgorithm.HS256);
        return java.util.Base64.getEncoder().encodeToString(key.getEncoded());
    }

    /**
     * Generate JWT token
     * @param subject the subject (usually user ID)
     * @param claims additional claims
     * @param secretKey the secret key for signing (must be at least 256 bits)
     * @param expirationSeconds token expiration time in seconds
     * @return the generated JWT token
     * @throws IllegalArgumentException if secret key is invalid
     */
    public static String generateToken(String subject, Map<String, Object> claims,
                                       String secretKey, long expirationSeconds) {
        validateSecretKey(secretKey);

        SecretKey key = Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        Instant expiration = now.plusSeconds(expirationSeconds);

        return Jwts.builder()
                .subject(subject)
                .claims(claims)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(key)
                .compact();
    }

    /**
     * Parse and validate JWT token
     * @param token the JWT token to parse
     * @param secretKey the secret key for verification
     * @return the claims from the token
     * @throws ExpiredJwtException if the token has expired
     * @throws MalformedJwtException if the token is malformed
     * @throws SignatureException if the signature is invalid
     * @throws IllegalArgumentException if secret key is invalid
     */
    public static Claims parseToken(String token, String secretKey)
            throws ExpiredJwtException, MalformedJwtException, SignatureException {
        validateSecretKey(secretKey);

        SecretKey key = Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));

        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Extract subject from token WITHOUT signature validation.
     * WARNING: This method does NOT verify the token signature.
     * Only use for non-security-critical operations like logging or debugging.
     * For any security decision, use parseToken() instead.
     *
     * @param token the JWT token
     * @return the subject claim, or null if extraction fails
     * @deprecated Use parseToken() for security-sensitive operations
     */
    @Deprecated
    public static String extractSubjectWithoutValidation(String token) {
        try {
            // Split token and decode payload without verification
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return null;
            }
            String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            // Simple JSON parsing to get sub claim
            if (payload.contains("\"sub\"")) {
                int start = payload.indexOf("\"sub\"") + 7;
                int end = payload.indexOf("\"", start);
                if (start > 6 && end > start) {
                    return payload.substring(start, end);
                }
            }
            return null;
        } catch (Exception e) {
            log.debug("Failed to extract subject from token (non-critical): {}", e.getMessage());
            return null;
        }
    }

    /**
     * Check if token is expired
     * @param token the JWT token
     * @param secretKey the secret key for verification
     * @return true if the token is expired or invalid
     */
    public static boolean isTokenExpired(String token, String secretKey) {
        try {
            Claims claims = parseToken(token, secretKey);
            return claims.getExpiration().before(new Date());
        } catch (ExpiredJwtException e) {
            log.debug("Token is expired");
            return true;
        } catch (MalformedJwtException e) {
            log.warn("Token is malformed");
            return true;
        } catch (SignatureException e) {
            log.warn("Token signature is invalid");
            return true;
        } catch (IllegalArgumentException e) {
            log.warn("Token validation failed: {}", e.getMessage());
            return true;
        }
    }

    /**
     * Get expiration time from token
     * @param token the JWT token
     * @param secretKey the secret key for verification
     * @return the expiration instant, or null if token is invalid
     */
    public static Instant getExpiration(String token, String secretKey) {
        try {
            Claims claims = parseToken(token, secretKey);
            return claims.getExpiration().toInstant();
        } catch (Exception e) {
            log.debug("Failed to get expiration from token: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Validate token and return claims if valid
     * @param token the JWT token
     * @param secretKey the secret key for verification
     * @return Claims if token is valid, null otherwise
     */
    public static Claims validateAndGetClaims(String token, String secretKey) {
        try {
            return parseToken(token, secretKey);
        } catch (JwtException e) {
            log.debug("Token validation failed: {}", e.getMessage());
            return null;
        } catch (IllegalArgumentException e) {
            log.warn("Invalid token or key: {}", e.getMessage());
            return null;
        }
    }
}
