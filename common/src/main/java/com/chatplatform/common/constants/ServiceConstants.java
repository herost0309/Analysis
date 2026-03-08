package com.chatplatform.common.constants;

/**
 * Service Constants
 */
public final class ServiceConstants {

    private ServiceConstants() {}

    // Redis Keys
    public static final String REDIS_SESSION_PREFIX = "session:";
    public static final String REDIS_CONN_PREFIX = "conn:";
    public static final String REDIS_TOKEN_BLACKLIST_PREFIX = "token:blacklist:";
    public static final String REDIS_RATE_LIMIT_PREFIX = "rate:";
    public static final String REDIS_SYNC_QUEUE = "chat:sync:pending";

    // Redis Channels
    public static final String CHANNEL_CHAT_MESSAGES = "chat:messages";
    public static final String CHANNEL_AGENT_MESSAGES = "agent:messages";
    public static final String CHANNEL_CHAT_RESPONSE = "chat:response";

    // Message Types
    public static final String MSG_TYPE_CHAT = "chat";
    public static final String MSG_TYPE_TEXT = "text";
    public static final String MSG_TYPE_AGENT = "agent";
    public static final String MSG_TYPE_SYSTEM = "system";
    public static final String MSG_TYPE_TYPING = "typing";

    // Sender Types
    public static final String SENDER_USER = "user";
    public static final String SENDER_BOT = "bot";
    public static final String SENDER_AGENT = "agent";
    public static final String SENDER_SYSTEM = "system";

    // Agent Session Status
    public static final String AGENT_STATUS_QUEUING = "QUEUING";
    public static final String AGENT_STATUS_CONNECTING = "CONNECTING";
    public static final String AGENT_STATUS_CONNECTED = "CONNECTED";
    public static final String AGENT_STATUS_COMPLETED = "COMPLETED";
    public static final String AGENT_STATUS_TRANSFERRED = "TRANSFERRED";
    public static final String AGENT_STATUS_ERROR = "ERROR";

    // Sync Status
    public static final String SYNC_STATUS_PENDING = "PENDING";
    public static final String SYNC_STATUS_SYNCED = "SYNCED";
    public static final String SYNC_STATUS_FAILED = "FAILED";
}
