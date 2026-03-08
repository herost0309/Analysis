package com.chatplatform.conversation.bot;

import com.chatplatform.common.dto.ChatMessage;
import com.chatplatform.conversation.config.BotProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bot Router Service
 * Routes messages to appropriate AI bot providers with intelligent routing
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BotRouterService {

    private final BotProperties botProperties;
    private final WebClient.Builder webClientBuilder;

    // Provider health status tracking
    private final Map<String, ProviderHealth> providerHealthMap = new ConcurrentHashMap<>();

    // Routing strategy constants
    private static final String STRATEGY_COST = "cost";
    private static final String STRATEGY_QUALITY = "quality";
    private static final String STRATEGY_COMPLIANCE = "compliance";
    private static final String STRATEGY_ROUND_ROBIN = "round_robin";

    /**
     * Process message with default bot provider and conversation history
     */
    public ChatMessage processMessage(ChatMessage userMessage, List<ChatMessage> conversationHistory) {
        String provider = selectOptimalProvider(userMessage, conversationHistory);
        return processWithProvider(userMessage, conversationHistory, provider);
    }

    /**
     * Process message with specific provider
     */
    public ChatMessage processWithProvider(ChatMessage userMessage, List<ChatMessage> conversationHistory, String providerName) {
        BotProperties.ProviderConfig config = botProperties.getProviders().get(providerName);

        if (config == null || !isProviderHealthy(providerName)) {
            log.warn("Provider not available: {}, selecting alternative", providerName);
            providerName = selectFallbackProvider(providerName);
            config = botProperties.getProviders().get(providerName);
        }

        if (config == null) {
            throw new IllegalStateException("No bot provider configured");
        }

        try {
            ChatMessage response = callBotApi(userMessage, conversationHistory, providerName, config);
            markProviderSuccess(providerName);
            return response;
        } catch (Exception e) {
            log.error("Failed to call bot provider: {}", providerName, e);
            markProviderFailure(providerName);

            // Try fallback provider
            String fallbackProvider = selectFallbackProvider(providerName);
            if (fallbackProvider != null) {
                log.info("Trying fallback provider: {}", fallbackProvider);
                BotProperties.ProviderConfig fallbackConfig = botProperties.getProviders().get(fallbackProvider);
                if (fallbackConfig != null) {
                    return callBotApi(userMessage, conversationHistory, fallbackProvider, fallbackConfig);
                }
            }

            throw new RuntimeException("Failed to get response from any bot provider", e);
        }
    }

    /**
     * Select optimal provider based on routing strategy
     */
    private String selectOptimalProvider(ChatMessage userMessage, List<ChatMessage> history) {
        BotProperties.RoutingConfig routing = botProperties.getRouting();
        String strategy = routing.getStrategy();

        if (strategy == null) {
            strategy = STRATEGY_ROUND_ROBIN;
        }

        List<String> availableProviders = getAvailableProviders();

        if (availableProviders.isEmpty()) {
            return routing.getDefaultProvider();
        }

        switch (strategy.toLowerCase()) {
            case STRATEGY_COST:
                return selectByCost(userMessage, availableProviders);
            case STRATEGY_QUALITY:
                return selectByQuality(userMessage, availableProviders);
            case STRATEGY_COMPLIANCE:
                return selectByCompliance(userMessage, availableProviders);
            case STRATEGY_ROUND_ROBIN:
            default:
                return selectRoundRobin(availableProviders);
        }
    }

    /**
     * Select provider based on cost optimization
     * Simple queries -> cheaper model, Complex queries -> more capable model
     */
    private String selectByCost(ChatMessage message, List<String> providers) {
        String content = message.getContent();
        boolean isComplex = isComplexQuery(content);

        for (String provider : providers) {
            BotProperties.ProviderConfig config = botProperties.getProviders().get(provider);
            if (config != null && config.getTags() != null) {
                if (isComplex && config.getTags().contains("premium")) {
                    return provider;
                }
                if (!isComplex && config.getTags().contains("economy")) {
                    return provider;
                }
            }
        }

        // Default to first available provider
        return providers.get(0);
    }

    /**
     * Select provider based on quality (response accuracy)
     */
    private String selectByQuality(ChatMessage message, List<String> providers) {
        // Select provider with best success rate
        String bestProvider = null;
        double bestScore = -1;

        for (String provider : providers) {
            ProviderHealth health = providerHealthMap.get(provider);
            if (health != null) {
                double score = health.getSuccessRate();
                if (score > bestScore) {
                    bestScore = score;
                    bestProvider = provider;
                }
            }
        }

        return bestProvider != null ? bestProvider : providers.get(0);
    }

    /**
     * Select provider based on compliance requirements
     * Sensitive data -> private/local deployment
     */
    private String selectByCompliance(ChatMessage message, List<String> providers) {
        String tenantId = message.getTenantId();

        // Check if tenant has compliance requirements
        for (String provider : providers) {
            BotProperties.ProviderConfig config = botProperties.getProviders().get(provider);
            if (config != null && config.getTags() != null) {
                // Prefer private/compliant providers for sensitive data
                if (config.getTags().contains("private") || config.getTags().contains("compliant")) {
                    return provider;
                }
            }
        }

        return providers.get(0);
    }

    /**
     * Round-robin selection for load balancing
     */
    private String selectRoundRobin(List<String> providers) {
        // Simple round-robin based on current time
        int index = (int) (System.currentTimeMillis() % providers.size());
        return providers.get(index);
    }

    /**
     * Determine if query is complex
     */
    private boolean isComplexQuery(String content) {
        if (content == null) return false;

        // Simple heuristics for complexity
        int wordCount = content.split("\\s+").length;
        boolean hasMultipleQuestions = content.split("[?？]").length > 2;
        boolean hasTechnicalTerms = content.matches(".*(?:代码|技术|复杂|详细|解释|分析|比较).*");
        boolean isLongQuery = wordCount > 50;

        return wordCount > 20 || hasMultipleQuestions || hasTechnicalTerms || isLongQuery;
    }

    /**
     * Get list of healthy providers
     */
    private List<String> getAvailableProviders() {
        List<String> available = new ArrayList<>();
        for (Map.Entry<String, BotProperties.ProviderConfig> entry : botProperties.getProviders().entrySet()) {
            if (isProviderHealthy(entry.getKey())) {
                available.add(entry.getKey());
            }
        }
        return available;
    }

    /**
     * Check if provider is healthy
     */
    private boolean isProviderHealthy(String providerName) {
        ProviderHealth health = providerHealthMap.get(providerName);
        if (health == null) {
            return true; // Assume healthy if no data
        }
        return health.isHealthy();
    }

    /**
     * Select fallback provider
     */
    private String selectFallbackProvider(String failedProvider) {
        BotProperties.RoutingConfig routing = botProperties.getRouting();

        // First check configured fallback
        String configuredFallback = routing.getFallbackProvider();
        if (configuredFallback != null && !configuredFallback.equals(failedProvider)) {
            if (isProviderHealthy(configuredFallback)) {
                return configuredFallback;
            }
        }

        // Find any other healthy provider
        for (String provider : getAvailableProviders()) {
            if (!provider.equals(failedProvider)) {
                return provider;
            }
        }

        return null;
    }

    /**
     * Mark provider as successful
     */
    private void markProviderSuccess(String providerName) {
        providerHealthMap.computeIfAbsent(providerName, k -> new ProviderHealth())
                .recordSuccess();
    }

    /**
     * Mark provider as failed
     */
    private void markProviderFailure(String providerName) {
        providerHealthMap.computeIfAbsent(providerName, k -> new ProviderHealth())
                .recordFailure();
    }

    /**
     * Call bot API with conversation history
     */
    private ChatMessage callBotApi(ChatMessage userMessage, List<ChatMessage> conversationHistory,
                                    String providerName, BotProperties.ProviderConfig config) {
        log.info("Calling bot provider: {} for session: {}", providerName, userMessage.getSessionId());

        WebClient webClient = webClientBuilder
                .baseUrl(config.getEndpoint())
                .build();

        BotRequest request = buildBotRequest(userMessage, conversationHistory, config);

        BotResponse response = webClient.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + config.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(BotResponse.class)
                .timeout(Duration.ofMillis(config.getTimeout()))
                .block();

        if (response == null || response.getChoices() == null || response.getChoices().isEmpty()) {
            throw new RuntimeException("Empty response from bot provider");
        }

        String botReply = response.getChoices().get(0).getMessage().getContent();

        return ChatMessage.builder()
                .messageId(UUID.randomUUID().toString())
                .sessionId(userMessage.getSessionId())
                .tenantId(userMessage.getTenantId())
                .userId(userMessage.getUserId())
                .content(botReply)
                .senderType("bot")
                .senderId(providerName)
                .messageType("chat")
                .timestamp(Instant.now())
                .metadata(Map.of("provider", providerName, "model", config.getModel()))
                .build();
    }

    /**
     * Build bot request with conversation history
     */
    private BotRequest buildBotRequest(ChatMessage userMessage, List<ChatMessage> history,
                                        BotProperties.ProviderConfig config) {
        List<BotRequest.Message> messages = new ArrayList<>();

        // Add system message if configured
        if (config.getSystemPrompt() != null) {
            messages.add(BotRequest.Message.builder()
                    .role("system")
                    .content(config.getSystemPrompt())
                    .build());
        }

        // Add conversation history (limited to last N messages)
        int maxHistoryMessages = config.getMaxHistoryMessages() != null ? config.getMaxHistoryMessages() : 10;
        int startIndex = Math.max(0, history.size() - maxHistoryMessages);

        for (int i = startIndex; i < history.size(); i++) {
            ChatMessage histMsg = history.get(i);
            String role = convertSenderTypeToRole(histMsg.getSenderType());
            messages.add(BotRequest.Message.builder()
                    .role(role)
                    .content(histMsg.getContent())
                    .build());
        }

        // Add current user message
        messages.add(BotRequest.Message.builder()
                .role("user")
                .content(userMessage.getContent())
                .build());

        return BotRequest.builder()
                .model(config.getModel())
                .messages(messages)
                .build();
    }

    /**
     * Convert sender type to OpenAI role
     */
    private String convertSenderTypeToRole(String senderType) {
        if (senderType == null) return "user";
        switch (senderType.toLowerCase()) {
            case "user":
                return "user";
            case "bot":
            case "system":
                return "assistant";
            case "agent":
                return "assistant";
            default:
                return "user";
        }
    }

    /**
     * Bot API Request
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class BotRequest {
        private String model;
        private List<Message> messages;

        @lombok.Data
        @lombok.Builder
        @lombok.NoArgsConstructor
        @lombok.AllArgsConstructor
        public static class Message {
            private String role;
            private String content;
        }
    }

    /**
     * Bot API Response
     */
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class BotResponse {
        private List<Choice> choices;

        @lombok.Data
        @lombok.NoArgsConstructor
        @lombok.AllArgsConstructor
        public static class Choice {
            private MessageContent message;
            private String finishReason;
        }

        @lombok.Data
        @lombok.NoArgsConstructor
        @lombok.AllArgsConstructor
        public static class MessageContent {
            private String role;
            private String content;
        }
    }

    /**
     * Provider health tracking
     */
    private static class ProviderHealth {
        private int successCount = 0;
        private int failureCount = 0;
        private long lastFailureTime = 0;
        private static final int RECOVERY_TIME_MS = 60000; // 1 minute

        public synchronized void recordSuccess() {
            successCount++;
        }

        public synchronized void recordFailure() {
            failureCount++;
            lastFailureTime = System.currentTimeMillis();
        }

        public synchronized double getSuccessRate() {
            int total = successCount + failureCount;
            if (total == 0) return 1.0;
            return (double) successCount / total;
        }

        public synchronized boolean isHealthy() {
            // If recently failed, check recovery time
            if (lastFailureTime > 0) {
                long timeSinceFailure = System.currentTimeMillis() - lastFailureTime;
                if (timeSinceFailure < RECOVERY_TIME_MS && failureCount > 2) {
                    return false;
                }
            }
            return getSuccessRate() >= 0.5;
        }
    }
}
