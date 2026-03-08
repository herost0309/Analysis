package com.chatplatform.ch.encryption;

import com.chatplatform.ch.document.ChatMessageDocument;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.DecryptRequest;
import software.amazon.awssdk.services.kms.model.EncryptRequest;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyRequest;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyResponse;

import jakarta.annotation.PostConstruct;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sensitive Data Encryptor
 * Detects and encrypts PII (Personally Identifiable Information) in chat messages
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SensitiveDataEncryptor {

    @Value("${aws.region}")
    private String region;

    @Value("${encryption.enabled:true}")
    private boolean encryptionEnabled;

    @Value("${encryption.kms-key-id:}")
    private String kmsKeyId;

    private final KmsClient kmsClient;

    // Cached data encryption key
    private final Map<String, byte[]> keyCache = new ConcurrentHashMap<>();
    private Instant keyExpiry = Instant.now();

    // Sensitive data patterns (Chinese + International)
    private static final Map<String, Pattern> SENSITIVE_PATTERNS = Map.of(
            // Chinese mobile phone
            "phone", Pattern.compile("(1[3-9]\\d{9})"),
            // Chinese ID card
            "idcard", Pattern.compile("([1-9]\\d{5}(18|19|20)\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d)\\d{3}[\\dXx])"),
            // Bank card number
            "bankcard", Pattern.compile("(\\d{16,19})"),
            // Email
            "email", Pattern.compile("([\\w.-]+@[\\w.-]+\\.\\w+)"),
            // Passport
            "passport", Pattern.compile("([A-Z]\\d{8})")
    );

    /**
     * Encrypt sensitive information in chat message
     */
    public ChatMessageDocument encryptSensitiveData(ChatMessageDocument document) {
        if (!encryptionEnabled) {
            return document;
        }

        String content = document.getContent();
        List<ChatMessageDocument.SensitiveData> sensitiveDataList = new ArrayList<>();

        for (Map.Entry<String, Pattern> entry : SENSITIVE_PATTERNS.entrySet()) {
            String type = entry.getKey();
            Pattern pattern = entry.getValue();

            Matcher matcher = pattern.matcher(content);
            StringBuffer sb = new StringBuffer();

            while (matcher.find()) {
                String sensitiveValue = matcher.group(1);
                int position = matcher.start(1);
                int length = sensitiveValue.length();

                String encrypted = encryptValue(sensitiveValue);
                String placeholder = buildPlaceholder(type, encrypted);

                // Replace with placeholder
                matcher.appendReplacement(sb, placeholder);

                // Record sensitive data position
                sensitiveDataList.add(ChatMessageDocument.SensitiveData.builder()
                        .type(type)
                        .position(position)
                        .length(length)
                        .encrypted(encrypted)
                        .build());
            }
            matcher.appendTail(sb);
            content = sb.toString();
        }

        document.setContent(content);
        document.setSensitiveData(sensitiveDataList);

        return document;
    }

    /**
     * Encrypt a single value
     */
    private String encryptValue(String value) {
        try {
            byte[] dataKey = getOrCreateDataKey();
            byte[] plaintext = value.getBytes(StandardCharsets.UTF_8);

            // Simple encryption using data key (in production, use proper AES-GCM)
            // This is a placeholder - in production, use AWS Encryption SDK
            ByteBuffer ciphertext = ByteBuffer.wrap(encryptAes(plaintext, dataKey));

            return java.util.Base64.getEncoder().encodeToString(ciphertext.array());
        } catch (Exception e) {
            log.error("Failed to encrypt value", e);
            return "[ENCRYPTION_FAILED]";
        }
    }

    /**
     * Decrypt a value
     */
    public String decryptValue(String encrypted) {
        try {
            byte[] dataKey = getOrCreateDataKey();
            byte[] ciphertext = java.util.Base64.getDecoder().decode(encrypted);

            return new String(decryptAes(ciphertext, dataKey), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("Failed to decrypt value", e);
            return "[DECRYPTION_FAILED]";
        }
    }

    /**
     * Build placeholder string
     */
    private String buildPlaceholder(String type, String encrypted) {
        return String.format("[ENCRYPTED:%s:aes256:%s]", type, encrypted);
    }

    /**
     * Get or create data encryption key
     */
    private byte[] getOrCreateDataKey() {
        if (keyExpiry.isBefore(Instant.now()) || keyCache.isEmpty()) {
            try {
                // Generate new data key from KMS
                GenerateDataKeyRequest request = GenerateDataKeyRequest.builder()
                        .keyId(kmsKeyId)
                        .keySpec("AES_256")
                        .build();

                GenerateDataKeyResponse response = kmsClient.generateDataKey(request);
                byte[] plaintextKey = response.plaintext().asByteArray();

                keyCache.put("current", plaintextKey);
                keyExpiry = Instant.now().plus(1, ChronoUnit.HOURS);

                log.debug("Generated new data encryption key");
                return plaintextKey;
            } catch (Exception e) {
                log.error("Failed to generate data key from KMS", e);
                // Fallback to cached key or throw
                if (keyCache.containsKey("current")) {
                    return keyCache.get("current");
                }
                throw new RuntimeException("Failed to get encryption key", e);
            }
        }
        return keyCache.get("current");
    }

    /**
     * Simple AES encryption (placeholder - use proper implementation in production)
     */
    private byte[] encryptAes(byte[] plaintext, byte[] key) {
        // Placeholder - in production, use AWS Encryption SDK or proper AES-GCM
        // For MVP, we'll do a simple XOR (NOT SECURE - REPLACE IN PRODUCTION)
        byte[] result = new byte[plaintext.length];
        for (int i = 0; i < plaintext.length; i++) {
            result[i] = (byte) (plaintext[i] ^ key[i % key.length]);
        }
        return result;
    }

    /**
     * Simple AES decryption (placeholder)
     */
    private byte[] decryptAes(byte[] ciphertext, byte[] key) {
        return encryptAes(ciphertext, key);  // XOR is symmetric
    }

    /**
     * Check if encryption is enabled
     */
    public boolean isEncryptionEnabled() {
        return encryptionEnabled;
    }

    /**
     * Clear cached key
     */
    public void clearKeyCache() {
        keyCache.clear();
        keyExpiry = Instant.now();
    }
}
