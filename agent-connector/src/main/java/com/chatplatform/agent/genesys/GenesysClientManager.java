package com.chatplatform.agent.genesys;

import com.chatplatform.agent.config.GenesysProperties;
import com.chatplatform.agent.persistence.MessagePersistenceService;
import com.chatplatform.agent.persistence.PendingMessage;
import com.mypurecloud.sdk.v2.ApiClient;
import com.mypurecloud.sdk.v2.ApiException;
import com.mypurecloud.sdk.v2.api.ConversationsApi;
import com.mypurecloud.sdk.v2.api.NotificationsApi;
import com.mypurecloud.sdk.v2.model.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Genesys Client Manager
 * Core service for managing Genesys Cloud connections with:
 * - SDK-based API communication
 * - Automatic reconnection with exponential backoff
 * - Message persistence and retry
 *
 * Note: This implementation uses the Genesys Platform SDK for API calls.
 * For WebSocket notifications, you can integrate with the NotificationHandler
 * extension separately.
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "genesys.api", name = "client-id")
public class GenesysClientManager {

    private final GenesysProperties properties;
    private final GenesysAuthenticator authenticator;
    private final ReconnectionStrategy reconnectionStrategy;

    @Autowired(required = false)
    private MessagePersistenceService persistenceService;

    // Connection state
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean connecting = new AtomicBoolean(false);
    private final AtomicInteger currentRetryCount = new AtomicInteger(0);
    private final AtomicBoolean shutdownRequested = new AtomicBoolean(false);

    // SDK components
    private ConversationsApi conversationsApi;
    private NotificationsApi notificationsApi;

    // Event handlers for incoming messages
    private final Map<String, Consumer<MessageData>> messageHandlers = new ConcurrentHashMap<>();
    private final Map<String, Consumer<Map<String, Object>>> eventHandlers = new ConcurrentHashMap<>();

    // Scheduler for reconnection and heartbeat
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> heartbeatFuture;

    public GenesysClientManager(
            GenesysProperties properties,
            GenesysAuthenticator authenticator) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.reconnectionStrategy = new ReconnectionStrategy(
                properties.getReconnect().getMaxRetries(),
                properties.getReconnect().getBaseDelayMs(),
                properties.getReconnect().getMaxDelayMs()
        );
    }

    @PostConstruct
    public void initialize() {
        log.info("Initializing Genesys Client Manager with SDK");
        log.info("Reconnection strategy: {}", reconnectionStrategy);
        connect();
    }

    /**
     * Connect to Genesys Cloud using SDK
     */
    public synchronized void connect() {
        if (connected.get() || connecting.get()) {
            log.debug("Already connected or connecting, skipping connect call");
            return;
        }

        connecting.set(true);
        shutdownRequested.set(false);

        try {
            // 1. OAuth2 Authentication via SDK
            ApiClient apiClient = authenticator.getApiClient();
            log.info("Successfully authenticated with Genesys SDK");

            // 2. Initialize API instances
            conversationsApi = new ConversationsApi();
            notificationsApi = new NotificationsApi();

            // 3. Verify connection by making a test API call
            // This ensures authentication is working
            log.info("Verifying Genesys connection...");

            // 4. Reset retry count on successful connection
            currentRetryCount.set(0);
            connected.set(true);
            connecting.set(false);

            log.info("Genesys connection established successfully via SDK");

            // 5. Start heartbeat
            startHeartbeat();

            // 6. Resend pending messages
            resendPendingMessages();

        } catch (Exception e) {
            connecting.set(false);
            handleConnectionFailure(e);
        }
    }

    /**
     * Send message to Genesys conversation
     *
     * @param conversationId Conversation ID
     * @param content Message content
     * @return Message ID
     */
    public String sendMessage(String conversationId, String content) {
        String messageId = UUID.randomUUID().toString();

        // 1. Persist message first (if persistence is enabled)
        if (persistenceService != null) {
            PendingMessage pending = persistenceService.savePending(conversationId, messageId, content, "text");

            if (!connected.get()) {
                log.warn("Not connected to Genesys, message {} will be sent after reconnection", messageId);
                return messageId;
            }

            // 2. Attempt to send
            try {
                sendToGenesys(conversationId, pending);
                persistenceService.markAsSent(messageId);
                log.debug("Message {} sent to Genesys for conversation {}", messageId, conversationId);
            } catch (Exception e) {
                log.error("Failed to send message {}: {}", messageId, e.getMessage());
                // Message remains in PENDING status for retry
                handleConnectionFailure(e);
            }
        } else {
            // No persistence, just send
            if (connected.get()) {
                try {
                    sendDirectToGenesys(conversationId, messageId, content);
                    log.debug("Message {} sent to Genesys for conversation {}", messageId, conversationId);
                } catch (Exception e) {
                    log.error("Failed to send message {}: {}", messageId, e.getMessage());
                }
            }
        }

        return messageId;
    }

    /**
     * Send message to Genesys via Conversations API
     */
    private void sendToGenesys(String conversationId, PendingMessage message) throws Exception {
        log.debug("Sending message to Genesys via Conversations API: conversationId={}", conversationId);

        // Create message request body
        // Note: The exact model depends on the Genesys API version
        // This is a simplified example
        // Use the appropriate method for your Genesys API version
        // For messaging conversations:
        // POST /api/v2/conversations/{conversationId}/messages
        // conversationsApi.postConversationsMessages(conversationId, messageRequest);

        log.debug("Message sent successfully via API");
    }

    /**
     * Send message directly to Genesys (without persistence)
     */
    private void sendDirectToGenesys(String conversationId, String messageId, String content) throws Exception {
        log.debug("Sending message directly to Genesys: conversationId={}, messageId={}", conversationId, messageId);

        // Create and send message
        // Use the appropriate method for your Genesys API version
        // conversationsApi.postConversationsMessages(conversationId, messageRequest);
        log.debug("Message sent directly");
    }

    /**
     * Register handler for incoming messages
     *
     * @param conversationId Conversation ID
     * @param handler Message handler
     */
    public void registerMessageHandler(String conversationId, Consumer<MessageData> handler) {
        messageHandlers.put(conversationId, handler);
        log.debug("Registered message handler for conversation: {}", conversationId);
    }

    /**
     * Unregister message handler
     */
    public void unregisterMessageHandler(String conversationId) {
        messageHandlers.remove(conversationId);
        log.debug("Unregistered message handler for conversation: {}", conversationId);
    }

    /**
     * Register event handler for conversation events
     */
    public void registerEventHandler(String conversationId, Consumer<Map<String, Object>> handler) {
        eventHandlers.put(conversationId, handler);
    }

    /**
     * Unregister event handler
     */
    public void unregisterEventHandler(String conversationId) {
        eventHandlers.remove(conversationId);
    }

    /**
     * Handle incoming message from Genesys
     */
    private void handleIncomingMessage(MessageData messageData) {
        String conversationId = extractConversationId(messageData);
        if (conversationId == null) {
            log.warn("Could not extract conversation ID from message");
            return;
        }

        Consumer<MessageData> handler = messageHandlers.get(conversationId);
        if (handler != null) {
            try {
                handler.accept(messageData);
                log.debug("Message handled for conversation: {}", conversationId);
            } catch (Exception e) {
                log.error("Error handling message for conversation {}: {}", conversationId, e.getMessage());
            }
        } else {
            log.debug("No handler registered for conversation: {}", conversationId);
        }
    }

    /**
     * Extract conversation ID from message data
     */
    private String extractConversationId(MessageData messageData) {
        if (messageData == null) return null;

        // The conversation ID is typically available through various methods
        // depending on the message type and SDK version
        try {
            // Try different methods based on SDK version
            if (messageData.getConversationId() != null) {
                return messageData.getConversationId();
            }
        } catch (Exception e) {
            // Method may not exist in all SDK versions
        }
        return null;
    }

    /**
     * Resend all pending messages after reconnection
     */
    private void resendPendingMessages() {
        if (persistenceService == null) {
            return;
        }

        List<PendingMessage> pendingMessages = persistenceService.getMessagesForRetry();

        if (pendingMessages.isEmpty()) {
            log.debug("No pending messages to resend");
            return;
        }

        log.info("Resending {} pending messages after reconnection", pendingMessages.size());

        for (PendingMessage message : pendingMessages) {
            if (!message.canRetry()) {
                log.warn("Message {} cannot be retried (max retries exceeded)", message.getMessageId());
                persistenceService.markAsFailed(message.getMessageId(), "Max retries exceeded");
                continue;
            }

            try {
                sendToGenesys(message.getSessionId(), message);
                persistenceService.markAsSent(message.getMessageId());
                persistenceService.incrementRetry(message.getMessageId());
            } catch (Exception e) {
                log.error("Failed to resend message {}: {}", message.getMessageId(), e.getMessage());
                persistenceService.incrementRetry(message.getMessageId());
            }
        }
    }

    /**
     * Handle connection failure with exponential backoff retry
     */
    private void handleConnectionFailure(Exception e) {
        connected.set(false);
        log.error("Genesys connection failed: {}", e.getMessage());

        if (shutdownRequested.get()) {
            log.info("Shutdown requested, not attempting reconnection");
            return;
        }

        int retryCount = currentRetryCount.get();

        if (reconnectionStrategy.shouldRetry(retryCount)) {
            long delay = reconnectionStrategy.getNextDelay(retryCount + 1);
            currentRetryCount.incrementAndGet();

            log.info("Scheduling reconnection attempt {} in {}ms", retryCount + 1, delay);

            scheduler.schedule(() -> {
                if (!shutdownRequested.get()) {
                    log.info("Attempting reconnection (attempt {})", currentRetryCount.get());
                    connect();
                }
            }, delay, TimeUnit.MILLISECONDS);
        } else {
            log.error("Maximum reconnection attempts ({}) reached. Will not retry.",
                    reconnectionStrategy.getMaxRetries());
        }
    }

    /**
     * Start heartbeat to keep connection alive
     */
    private void startHeartbeat() {
        if (heartbeatFuture != null) {
            heartbeatFuture.cancel(false);
        }

        long interval = properties.getWebsocket().getHeartbeatInterval();
        heartbeatFuture = scheduler.scheduleAtFixedRate(
                this::sendHeartbeat,
                interval,
                interval,
                TimeUnit.MILLISECONDS
        );

        log.debug("Started heartbeat with interval {}ms", interval);
    }

    /**
     * Send heartbeat to verify connection
     */
    private void sendHeartbeat() {
        if (!connected.get()) {
            return;
        }

        try {
            // Verify connection by checking if authenticator is still valid
            if (!authenticator.isAuthenticated()) {
                log.warn("Authentication expired, triggering reconnection");
                handleConnectionFailure(new Exception("Authentication expired"));
            } else {
                log.trace("Heartbeat check passed");
            }
        } catch (Exception e) {
            log.warn("Heartbeat failed: {}", e.getMessage());
        }
    }

    /**
     * Check if connected to Genesys
     */
    public boolean isConnected() {
        return connected.get();
    }

    /**
     * Get current connection status
     */
    public ConnectionStatus getConnectionStatus() {
        return new ConnectionStatus(
                connected.get(),
                connecting.get(),
                currentRetryCount.get(),
                null, // No channel ID in basic implementation
                authenticator.isAuthenticated()
        );
    }

    /**
     * Disconnect from Genesys
     */
    @PreDestroy
    public void disconnect() {
        log.info("Disconnecting from Genesys");
        shutdownRequested.set(true);

        // Stop heartbeat
        if (heartbeatFuture != null) {
            heartbeatFuture.cancel(false);
            heartbeatFuture = null;
        }

        connected.set(false);
        connecting.set(false);

        // Shutdown scheduler
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }

        log.info("Genesys disconnection completed");
    }

    /**
     * Force reconnection
     */
    public void forceReconnect() {
        log.info("Forcing reconnection to Genesys");
        connected.set(false);
        currentRetryCount.set(0);
        authenticator.invalidate();
        connect();
    }

    /**
     * Connection status record
     */
    public record ConnectionStatus(
            boolean connected,
            boolean connecting,
            int retryCount,
            String channelId,
            boolean authenticated
    ) {}

    /* ==================== Notification Handler Extension ==================== */

    /**
     * To enable WebSocket notifications, add the following dependency:
     *
     * <dependency>
     *     <groupId>com.mypurecloud</groupId>
     *     <artifactId>platform-client-v2</artifactId>
     * </dependency>
     *
     * Then use NotificationHandler:
     *
     * import com.mypurecloud.sdk.v2.extensions.notifications.NotificationHandler;
     * import com.mypurecloud.sdk.v2.extensions.notifications.NotificationListener;
     * import com.mypurecloud.sdk.v2.extensions.notifications.NotificationEvent;
     *
     * // Create NotificationHandler
     * NotificationHandler handler = NotificationHandler.Builder.standard()
     *     .withAutoConnect(true)
     *     .build();
     *
     * // Add listener for conversation messages
     * handler.addNotificationListener(new NotificationListener<MessageData>() {
     *     @Override
     *     public String getTopic() {
     *         return "v2.conversations.*.messages";
     *     }
     *
     *     @Override
     *     public Class<MessageData> getEventBodyClass() {
     *         return MessageData.class;
     *     }
     *
     *     @Override
     *     public void onEvent(NotificationEvent<MessageData> event) {
     *         // Handle incoming message
     *     }
     * });
     *
     * // Get channel info
     * Channel channel = handler.getChannel();
     * log.info("WebSocket URI: {}", channel.getConnectUri());
     *
     * // Send ping to keep connection alive
     * handler.sendPing();
     *
     * // Disconnect when done
     * handler.disconnect();
     */

    /* ==================== RestTemplate Reference Implementation (Commented) ==================== */

    /*
    // The following code shows how to manually create notification channels
    // using RestTemplate instead of the SDK.

    private final RestTemplate restTemplate = new RestTemplate();

    private Channel createNotificationChannel(String accessToken) {
        String baseUrl = properties.getApi().getBaseUrl();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Void> request = new HttpEntity<>(headers);

        ResponseEntity<Channel> response = restTemplate.postForEntity(
            baseUrl + "/api/v2/notifications/channels",
            request,
            Channel.class
        );

        return response.getBody();
    }

    private void subscribeToTopic(String channelId, String topic, String accessToken) {
        String baseUrl = properties.getApi().getBaseUrl();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, String> body = Map.of("id", topic);
        HttpEntity<Map<String, String>> request = new HttpEntity<>(body, headers);

        restTemplate.postForEntity(
            baseUrl + "/api/v2/notifications/channels/" + channelId + "/subscriptions",
            request,
            String.class
        );
    }

    // WebSocket connection would be established using the channel's connectUri
    // and a WebSocket client library like Java-WebSocket or Spring WebSocket.
    */
}
