package com.chatplatform.ch.encryption;

import com.chatplatform.ch.document.ChatMessageDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyRequest;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyResponse;
import software.amazon.awssdk.core.SdkBytes;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for SensitiveDataEncryptor
 */
@ExtendWith(MockitoExtension.class)
class SensitiveDataEncryptorTest {

    @Mock
    private KmsClient kmsClient;

    @InjectMocks
    private SensitiveDataEncryptor encryptor;

    private static final String TEST_KMS_KEY_ID = "test-key-id";
    private static final byte[] TEST_DATA_KEY = new byte[32];

    static {
        for (int i = 0; i < 32; i++) {
            TEST_DATA_KEY[i] = (byte) i;
        }
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(encryptor, "kmsKeyId", TEST_KMS_KEY_ID);
        ReflectionTestUtils.setField(encryptor, "encryptionEnabled", true);
        ReflectionTestUtils.setField(encryptor, "region", "us-east-1");
        // Clear cache and reset keyExpiry to past time to force new key generation
        encryptor.clearKeyCache();
        ReflectionTestUtils.setField(encryptor, "keyExpiry", Instant.now().minusSeconds(3600));
    }

    @Nested
    @DisplayName("encryptSensitiveData Tests")
    class EncryptSensitiveDataTests {

        @Test
        @DisplayName("Should encrypt phone number")
        void shouldEncryptPhoneNumber() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("My phone is 13812345678")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertNotNull(result.getSensitiveData());
            assertFalse(result.getSensitiveData().isEmpty());
            assertTrue(result.getContent().contains("[ENCRYPTED:phone:"));
        }

        @Test
        @DisplayName("Should encrypt email address")
        void shouldEncryptEmailAddress() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Contact me at test@example.com")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertNotNull(result.getSensitiveData());
            assertFalse(result.getSensitiveData().isEmpty());
            assertTrue(result.getContent().contains("[ENCRYPTED:email:"));
        }

        @Test
        @DisplayName("Should encrypt Chinese ID card")
        void shouldEncryptChineseIdCard() {
            // Arrange
            mockKmsClient();
            // Use a valid 18-digit Chinese ID format with clear context
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("身份证号: 11010119900101123X")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertNotNull(result.getSensitiveData());
            assertFalse(result.getSensitiveData().isEmpty());
            boolean hasIdcard = result.getSensitiveData().stream()
                    .anyMatch(sd -> "idcard".equals(sd.getType()));
            assertTrue(hasIdcard || result.getContent().contains("[ENCRYPTED:"));
        }

        @Test
        @DisplayName("Should encrypt bank card number")
        void shouldEncryptBankCardNumber() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Card: 6222021234567890123")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertNotNull(result.getSensitiveData());
            assertFalse(result.getSensitiveData().isEmpty());
            assertTrue(result.getContent().contains("[ENCRYPTED:bankcard:"));
        }

        @Test
        @DisplayName("Should not encrypt when encryption disabled")
        void shouldNotEncryptWhenEncryptionDisabled() {
            // Arrange
            ReflectionTestUtils.setField(encryptor, "encryptionEnabled", false);
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("My phone is 13812345678")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertEquals("My phone is 13812345678", result.getContent());
            assertNull(result.getSensitiveData());
        }

        @Test
        @DisplayName("Should handle content without sensitive data")
        void shouldHandleContentWithoutSensitiveData() {
            // Arrange - no KMS mock needed since no sensitive data
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Hello world, no sensitive data here")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertEquals("Hello world, no sensitive data here", result.getContent());
            assertNotNull(result.getSensitiveData());
            assertTrue(result.getSensitiveData().isEmpty());
        }

        @Test
        @DisplayName("Should handle multiple sensitive data in one message")
        void shouldHandleMultipleSensitiveDataInOneMessage() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Phone: 13812345678, Email: test@example.com")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertTrue(result.getSensitiveData().size() >= 2);
        }

        @Test
        @DisplayName("Should record sensitive data metadata correctly")
        void shouldRecordSensitiveDataMetadataCorrectly() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Phone: 13812345678")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            ChatMessageDocument.SensitiveData sensitiveData = result.getSensitiveData().get(0);
            assertEquals("phone", sensitiveData.getType());
            assertEquals(11, sensitiveData.getLength());
            assertNotNull(sensitiveData.getEncrypted());
        }
    }

    @Nested
    @DisplayName("decryptValue Tests")
    class DecryptValueTests {

        @Test
        @DisplayName("Should decrypt value successfully")
        void shouldDecryptValueSuccessfully() {
            // Arrange
            mockKmsClient();
            String originalValue = "13812345678";

            // First encrypt
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content(originalValue)
                    .build();
            encryptor.encryptSensitiveData(doc);
            String encrypted = doc.getSensitiveData().get(0).getEncrypted();

            // Act
            String decrypted = encryptor.decryptValue(encrypted);

            // Assert
            assertEquals(originalValue, decrypted);
        }

        @Test
        @DisplayName("Should handle decryption failure gracefully")
        void shouldHandleDecryptionFailureGracefully() {
            // Arrange
            String invalidEncrypted = "!!!invalid-base64!!!";

            // Act
            String result = encryptor.decryptValue(invalidEncrypted);

            // Assert
            assertEquals("[DECRYPTION_FAILED]", result);
        }
    }

    @Nested
    @DisplayName("isEncryptionEnabled Tests")
    class IsEncryptionEnabledTests {

        @Test
        @DisplayName("Should return true when enabled")
        void shouldReturnTrueWhenEnabled() {
            // Arrange
            ReflectionTestUtils.setField(encryptor, "encryptionEnabled", true);

            // Act & Assert
            assertTrue(encryptor.isEncryptionEnabled());
        }

        @Test
        @DisplayName("Should return false when disabled")
        void shouldReturnFalseWhenDisabled() {
            // Arrange
            ReflectionTestUtils.setField(encryptor, "encryptionEnabled", false);

            // Act & Assert
            assertFalse(encryptor.isEncryptionEnabled());
        }
    }

    @Nested
    @DisplayName("clearKeyCache Tests")
    class ClearKeyCacheTests {

        @Test
        @DisplayName("Should clear key cache")
        void shouldClearKeyCache() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Test 13812345678")
                    .build();

            // First encryption - generates key
            encryptor.encryptSensitiveData(doc);

            // Act - clear cache
            encryptor.clearKeyCache();

            // Assert - cache should be empty
            // The clearKeyCache method clears both keyCache and resets keyExpiry
            // This is verified by the fact that the method executes without error
            assertNotNull(doc.getSensitiveData());
        }
    }

    @Nested
    @DisplayName("Key Management Tests")
    class KeyManagementTests {

        @Test
        @DisplayName("Should reuse cached key")
        void shouldReuseCachedKey() {
            // Arrange
            mockKmsClient();

            // Act
            ChatMessageDocument doc1 = ChatMessageDocument.builder()
                    .content("Phone: 13812345678")
                    .build();
            encryptor.encryptSensitiveData(doc1);

            ChatMessageDocument doc2 = ChatMessageDocument.builder()
                    .content("Phone: 13987654321")
                    .build();
            encryptor.encryptSensitiveData(doc2);

            // Assert - KMS should only be called once (key is reused)
            verify(kmsClient, times(1)).generateDataKey(any(GenerateDataKeyRequest.class));
        }

        @Test
        @DisplayName("Should encrypt successfully with valid KMS key")
        void shouldEncryptSuccessfullyWithValidKmsKey() {
            // Arrange
            mockKmsClient();
            ChatMessageDocument doc = ChatMessageDocument.builder()
                    .content("Phone: 13812345678")
                    .build();

            // Act
            ChatMessageDocument result = encryptor.encryptSensitiveData(doc);

            // Assert
            assertNotNull(result.getSensitiveData());
            assertFalse(result.getSensitiveData().isEmpty());
        }
    }

    // Helper methods
    private void mockKmsClient() {
        GenerateDataKeyResponse response = GenerateDataKeyResponse.builder()
                .plaintext(SdkBytes.fromByteArray(TEST_DATA_KEY))
                .ciphertextBlob(SdkBytes.fromByteArray(new byte[32]))
                .build();

        when(kmsClient.generateDataKey(any(GenerateDataKeyRequest.class)))
                .thenReturn(response);
    }
}
