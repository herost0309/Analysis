package com.chatplatform.conversation.sqs;

import com.chatplatform.common.dto.ChatMessage;
import com.chatplatform.common.util.JsonUtils;
import com.chatplatform.conversation.service.ConversationProcessingService;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * SQS Message Queue Listener
 * Receives messages from SQS and processes them
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageQueueListener {

    private final ConversationProcessingService processingService;

    /**
     * Listen for incoming chat messages
     */
    @SqsListener("chat-messages")
    public void handleChatMessage(String messageBody) {
        log.info("Received message from SQS");

        try {
            ChatMessage message = JsonUtils.fromJson(messageBody, ChatMessage.class);
            if (message == null) {
                log.warn("Failed to parse message from SQS");
                return;
            }

            log.debug("Processing message: sessionId={}, messageId={}",
                    message.getSessionId(), message.getMessageId());

            // Process the message
            processingService.processMessage(message);

        } catch (Exception e) {
            log.error("Error processing SQS message", e);
            // Message will be retried based on SQS DLQ configuration
            throw new RuntimeException("Failed to process message", e);
        }
    }
}
