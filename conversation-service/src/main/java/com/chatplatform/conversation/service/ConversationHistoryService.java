package com.chatplatform.conversation.service;

import com.chatplatform.common.dto.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Conversation History Service
 * Manages conversation history in Redis
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationHistoryService {

    private final StringRedisTemplate redisTemplate;

    private static final String HISTORY_PREFIX = "conversation:history:";
    private static final String CONTEXT_PREFIX = "conversation:context:";
    private static final int MAX_HISTORY_SIZE = 100;
    private static final long CONTEXT_TTL = 3600; // 1 hour

    /**
     * Add message to conversation history
     */
    public void addToHistory(ChatMessage message) {
        String key = HISTORY_PREFIX + message.getSessionId();

        // Add message to list (left push)
        redisTemplate.opsForList().leftPush(key, toJson(message));

        // Trim to max size
        redisTemplate.opsForList().trim(key, 0, -MAX_HISTORY_SIZE);

        // Set expiry (7 days)
        redisTemplate.expire(key, 7, TimeUnit.DAYS);
    }

    /**
     * Get conversation history
     */
    public List<ChatMessage> getHistory(String sessionId) {
        String key = HISTORY_PREFIX + sessionId;
        List<String> messages = redisTemplate.opsForList().range(key, 0, -1);

        List<ChatMessage> result = new ArrayList<>();
        for (String json : messages) {
                ChatMessage message = fromJson(json);
                if (message != null) {
                    result.add(message);
                }
        }

        return result;
    }

    /**
     * Store conversation context
     */
    public void storeContext(String sessionId, Object context) {
        String key = CONTEXT_PREFIX + sessionId;
        redisTemplate.opsForValue().set(key, toJson(context), CONTEXT_TTL, TimeUnit.SECONDS);
    }

    /**
     * Get conversation context
     */
    public Object getContext(String sessionId) {
        String key = CONTEXT_PREFIX + sessionId;
        String json = redisTemplate.opsForValue().get(key);
        return json != null ? fromJson(json) : null;
    }

    private String toJson(Object object) {
        return com.chatplatform.common.util.JsonUtils.toJson(object);
    }

    private <T> T fromJson(String json) {
        return com.chatplatform.common.util.JsonUtils.fromJson(json, (Class<T>) (Object) Object.class);
    }
}
