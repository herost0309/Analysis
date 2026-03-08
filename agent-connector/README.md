# Agent Connector

Agent Connector 是一个用于连接 Genesys Cloud 的客服代理连接器服务，基于 **Genesys Cloud Java SDK** 实现，提供可靠的 WebSocket 连接管理、OAuth2 认证、自动重连和消息持久化功能。

> **SDK 版本**: `com.mypurecloud:platform-client-v2:149.0.0`

## 目录结构

```
src/main/java/com/chatplatform/agent/
├── AgentConnectorApplication.java      # Spring Boot 应用入口
│
├── config/                              # 配置类
│   ├── GenesysHealthIndicator.java     # Genesys 健康检查指示器
│   └── GenesysProperties.java          # Genesys 配置属性映射
│
├── controller/                          # REST API 控制器
│   └── AgentConnectorController.java   # 代理连接 API 端点
│
├── dto/                                # 数据传输对象
│   ├── AgentRequest.java               # 请求人工客服
│   ├── AgentSession.java               # 代理会话信息
│   ├── AgentSessionStatus.java         # 会话状态响应
│   └── MessageRequest.java             # 消息发送请求
│
├── genesys/                            # Genesys 核心组件 (SDK 实现)
│   ├── GenesysAuthenticator.java       # OAuth2 认证处理器 (SDK)
│   ├── GenesysClientManager.java       # 主连接管理器 (NotificationHandler)
│   ├── NoOpGenesysClientManager.java   # 未配置时的回退实现
│   └── ReconnectionStrategy.java       # 指数退避重连策略
│
├── persistence/                        # 数据持久化层
│   ├── MessagePersistenceService.java  # MongoDB 消息持久化服务
│   ├── NoOpMessagePersistenceService.java # 回退持久化服务
│   ├── PendingMessage.java             # 待发送消息实体
│   └── PendingMessageRepository.java   # MongoDB 仓库接口
│
└── service/                            # 业务逻辑服务
    ├── AgentConnectorService.java      # 代理路由主服务
    ├── GenesysConnectionPool.java      # WebSocket 连接池
    ├── GenesysWebSocketClient.java     # WebSocket 客户端封装
    └── MessageBridgeService.java       # 用户与代理消息桥接
```

### 目录职责说明

| 目录 | 职责 |
|------|------|
| `config/` | 管理应用配置，包括 Genesys API 凭据、WebSocket 端点、重连策略等配置 |
| `controller/` | 提供 REST API 端点，处理代理请求、消息发送、会话管理等 |
| `dto/` | 定义 API 请求和响应的数据结构 |
| `genesys/` | **核心模块**，使用 Genesys SDK 处理连接、认证、WebSocket 通知 |
| `persistence/` | MongoDB 消息持久化，确保消息在断线时不丢失 |
| `service/` | 业务逻辑层，包括连接池管理和消息桥接 |

---

## Genesys SDK 架构

### 核心 SDK 类说明

本服务使用 Genesys Cloud Java SDK 的以下核心类：

| SDK 类 | 用途 | 所在文件 |
|--------|------|----------|
| `ApiClient` | SDK 客户端，管理认证和 API 调用 | `GenesysAuthenticator.java` |
| `NotificationHandler` | WebSocket 通知处理器，管理连接和订阅 | `GenesysClientManager.java` |
| `NotificationListener<T>` | 通知监听器接口，处理收到的消息 | `GenesysClientManager.java` |
| `WebSocketListener` | WebSocket 状态监听器 | `GenesysClientManager.java` |
| `ConversationsApi` | 会话 API，用于发送消息 | `GenesysClientManager.java` |
| `NotificationsApi` | 通知 API，管理订阅 | `GenesysClientManager.java` |

---

## 消息通信流程详解

### 1. 认证流程 (GenesysAuthenticator)

使用 SDK 的 `ApiClient.Builder` 进行 OAuth2 认证：

```
┌─────────────────┐     ┌─────────────────┐     ┌─────────────────┐
│  Application    │────>│  ApiClient      │────>│  Access Token   │
│  (Client ID)    │     │  authorizeCred  │     │  (自动管理)     │
└─────────────────┘     └─────────────────┘     └─────────────────┘
```

**代码示例** (`GenesysAuthenticator.java:44-86`):

```java
public synchronized ApiClient authenticate() {
    // 1. 获取配置
    String clientId = properties.getApi().getClientId();
    String clientSecret = properties.getApi().getClientSecret();
    PureCloudRegionHosts region = getRegionHost(properties.getApi().getRegion());

    // 2. 使用 SDK Builder 创建 ApiClient
    apiClient = ApiClient.Builder.standard()
            .withBasePath(region)
            .build();

    // 3. 执行 OAuth2 Client Credentials 认证
    ApiResponse<OAuthClient> authResponse = apiClient.authorizeClientCredentials(clientId, clientSecret);

    // 4. 设置为默认客户端
    Configuration.setDefaultApiClient(apiClient);

    return apiClient;
}
```

### 2. WebSocket 连接与订阅流程

#### 关于订阅后的双向通信

**重要**: Genesys WebSocket 订阅后**不是直接的双向通信**。消息的收发通过不同通道：

```
┌──────────────────────────────────────────────────────────────────────┐
│                        Genesys Cloud                                 │
│                                                                      │
│  ┌─────────────────────┐         ┌─────────────────────┐           │
│  │  Notification       │         │  Conversations API  │           │
│  │  Channel (WebSocket)│         │  (HTTP REST)        │           │
│  │                     │         │                     │           │
│  │  用于接收消息通知   │         │  用于发送消息       │           │
│  └──────────┬──────────┘         └──────────┬──────────┘           │
│             │                               │                       │
└─────────────┼───────────────────────────────┼───────────────────────┘
              │                               │
              │ WebSocket                     │ HTTP POST
              │ (接收)                        │ (发送)
              │                               │
              ▼                               ▼
┌─────────────────────────────────────────────────────────────────────┐
│                      Agent Connector                                │
│                                                                     │
│  ┌────────────────────────┐      ┌────────────────────────┐        │
│  │  NotificationHandler   │      │  ConversationsApi      │        │
│  │  (接收消息)            │      │  (发送消息)            │        │
│  └────────────────────────┘      └────────────────────────┘        │
└─────────────────────────────────────────────────────────────────────┘
```

### 3. 消息接收流程

消息通过 **NotificationHandler** + **NotificationListener** 接收：

#### 3.1 创建 NotificationHandler

**代码位置**: `GenesysClientManager.java:138-151`

```java
private void createNotificationChannelWithSdk() throws Exception {
    // 使用 SDK Builder 创建 NotificationHandler
    notificationHandler = NotificationHandler.Builder.standard()
            .withWebSocketListener(new GenesysWebSocketListener())  // 连接状态监听
            .withAutoConnect(true)                                   // 自动连接
            .build();

    // 获取通知通道信息
    notificationChannel = notificationHandler.getChannel();
    log.info("WebSocket connect URI: {}", notificationChannel.getConnectUri());
}
```

#### 3.2 实现消息监听器

**代码位置**: `GenesysClientManager.java:577-596`

```java
/**
 * 会话消息监听器 - 处理收到的消息
 */
private class ConversationMessageListener implements NotificationListener<MessageData> {

    @Override
    public String getTopic() {
        // 订阅所有会话的消息
        return "v2.conversations.*.messages";
    }

    @Override
    public Class<MessageData> getEventBodyClass() {
        // 消息体类型
        return MessageData.class;
    }

    @Override
    public void onEvent(NotificationEvent<MessageData> event) {
        // 处理收到的消息
        MessageData messageData = event.getEventBody();
        handleIncomingMessage(messageData);
    }
}
```

#### 3.3 订阅主题

**代码位置**: `GenesysClientManager.java:156-189`

```java
private void subscribeToConversationTopics() throws Exception {
    // 添加消息监听器
    notificationHandler.addNotificationListener(new ConversationMessageListener());

    // 添加通道元数据监听器 (心跳)
    notificationHandler.addNotificationListener(new ChannelMetadataListener());
}
```

#### 3.4 处理收到的消息

**代码位置**: `GenesysClientManager.java:306-324`

```java
private void handleIncomingMessage(MessageData messageData) {
    // 提取会话 ID
    String conversationId = extractConversationId(messageData);

    // 查找注册的消息处理器
    Consumer<MessageData> handler = messageHandlers.get(conversationId);
    if (handler != null) {
        handler.accept(messageData);  // 调用业务处理器
    }
}
```

### 4. 消息发送流程

消息通过 **ConversationsApi** 发送 (HTTP REST API):

#### 4.1 发送消息方法

**代码位置**: `GenesysClientManager.java:198-233`

```java
public String sendMessage(String conversationId, String content) {
    String messageId = UUID.randomUUID().toString();

    // 1. 先持久化消息 (确保不丢失)
    if (persistenceService != null) {
        PendingMessage pending = persistenceService.savePending(
            conversationId, messageId, content, "text");

        if (!connected.get()) {
            // 未连接时消息保持待发状态，重连后发送
            return messageId;
        }

        try {
            // 2. 通过 ConversationsApi 发送
            sendToGenesys(conversationId, pending);
            persistenceService.markAsSent(messageId);
        } catch (Exception e) {
            // 发送失败，消息保持待发状态
            handleConnectionFailure(e);
        }
    }

    return messageId;
}
```

#### 4.2 调用 Conversations API

**代码位置**: `GenesysClientManager.java:238-255`

```java
private void sendToGenesys(String conversationId, PendingMessage message) throws Exception {
    // 创建消息体
    MessageBody messageBody = new MessageBody();
    messageBody.setType(MessageBody.TypeEnum.TEXT);
    messageBody.setText(message.getContent());

    // 调用 Genesys Conversations API 发送消息
    // POST /api/v2/conversations/{conversationId}/messages
    conversationsApi.postConversationsMessageMessages(conversationId, List.of(messageBody));
}
```

### 5. 消息流向总结

| 操作 | 通道 | SDK 类 | 方向 | 文件位置 |
|------|------|--------|------|----------|
| **接收消息** | WebSocket | `NotificationHandler` + `NotificationListener` | Genesys → Agent Connector | `GenesysClientManager.java:577-596` |
| **发送消息** | HTTP REST | `ConversationsApi` | Agent Connector → Genesys | `GenesysClientManager.java:238-255` |
| **连接状态** | WebSocket | `WebSocketListener` | 双向 | `GenesysClientManager.java:539-572` |
| **心跳保活** | WebSocket | `NotificationHandler.sendPing()` | Agent Connector → Genesys | `GenesysClientManager.java:428-438` |

---

## 开发者使用指南

### 1. 注册消息处理器

为特定会话注册消息处理器，接收来自 Genesys 的消息：

```java
@Autowired
private GenesysClientManager genesysClientManager;

// 注册消息处理器
genesysClientManager.registerMessageHandler(conversationId, messageData -> {
    // 处理收到的消息
    String textBody = messageData.getTextBody();
    System.out.println("收到消息: " + textBody);

    // 业务逻辑处理...
});

// 不再需要时注销
genesysClientManager.unregisterMessageHandler(conversationId);
```

### 2. 发送消息给 Genesys

```java
// 发送文本消息
String messageId = genesysClientManager.sendMessage(conversationId, "Hello from Agent Connector!");

// 消息会自动持久化，断线重连后自动重发
```

### 3. 检查连接状态

```java
// 检查是否已连接
if (genesysClientManager.isConnected()) {
    // 可以发送消息
}

// 获取详细连接状态
GenesysClientManager.ConnectionStatus status = genesysClientManager.getConnectionStatus();
System.out.println("连接状态: " + status.connected());
System.out.println("通道 ID: " + status.channelId());
System.out.println("已认证: " + status.authenticated());
```

### 4. 强制重连

```java
// 手动触发重连
genesysClientManager.forceReconnect();
```

### 5. 实现自定义监听器

如需监听其他类型的 Genesys 事件，可实现 `NotificationListener`:

```java
public class CustomEventListener implements NotificationListener<CustomEventData> {

    @Override
    public String getTopic() {
        // 例如: 监听用户状态变化
        return "v2.users.{userId}.presence";
    }

    @Override
    public Class<CustomEventData> getEventBodyClass() {
        return CustomEventData.class;
    }

    @Override
    public void onEvent(NotificationEvent<CustomEventData> event) {
        CustomEventData data = event.getEventBody();
        // 处理事件
    }
}

// 注册监听器
notificationHandler.addNotificationListener(new CustomEventListener());
```

---

## WebSocket 连接状态管理

### WebSocketListener 实现

**代码位置**: `GenesysClientManager.java:539-572`

```java
private class GenesysWebSocketListener implements WebSocketListener {

    @Override
    public void onWebSocketConnected() {
        log.info("WebSocket 连接成功");
        connected.set(true);
        currentRetryCount.set(0);  // 重置重试计数
    }

    @Override
    public void onWebSocketDisconnected() {
        log.warn("WebSocket 断开连接");
        connected.set(false);

        if (!shutdownRequested.get()) {
            // 触发自动重连
            handleConnectionFailure(new Exception("WebSocket disconnected"));
        }
    }

    @Override
    public void onWebSocketError(Exception e) {
        log.error("WebSocket 错误: {}", e.getMessage());
        handleConnectionFailure(e);
    }

    @Override
    public void onWebSocketPingSent() {
        log.trace("发送心跳 Ping");
    }

    @Override
    public void onWebSocketPongReceived() {
        log.trace("收到心跳 Pong");
    }
}
```

---

## 连接断线与重连

### 重连策略

采用**指数退避算法 (Exponential Backoff)** 进行重连，避免服务器压力过大。

#### 指数退避算法 (ReconnectionStrategy.java)

```
延迟公式: delay = baseDelay * 2^(retryCount-1) + jitter

示例 (baseDelay=1000ms):
  第1次重试: 1000ms + 随机抖动
  第2次重试: 2000ms + 随机抖动
  第3次重试: 4000ms + 随机抖动
```

#### 重连配置

```yaml
genesys:
  reconnect:
    max-retries: 3           # 最大重试次数
    base-delay-ms: 1000      # 基础延迟（毫秒）
    max-delay-ms: 30000      # 最大延迟上限（毫秒）
```

### 消息持久化与重发

断线期间的消息会被持久化到 MongoDB，重连后自动重发。

#### 消息状态流转

```
PENDING → SENT → DELIVERED
    ↓
  FAILED (超过最大重试次数)
```

---

## 配置项

### application.yml

```yaml
genesys:
  api:
    base-url: https://api.mypurecloud.com
    client-id: ${GENESYS_CLIENT_ID}
    client-secret: ${GENESYS_CLIENT_SECRET}
    region: us-east-1

  websocket:
    endpoint: wss://streaming.mypurecloud.com
    heartbeat-interval: 30000

  reconnect:
    max-retries: 3
    base-delay-ms: 1000
    max-delay-ms: 30000

  message:
    persistence-enabled: true
    retry-on-failure: true
    max-message-age-hours: 24

  pool:
    max-size: 50
    idle-timeout: 300000
```

### 环境变量

```bash
# Genesys 配置
GENESYS_API_URL=https://api.mypurecloud.com
GENESYS_CLIENT_ID=your-client-id
GENESYS_CLIENT_SECRET=your-client-secret
GENESYS_REGION=us-east-1

# 重连配置
GENESYS_MAX_RETRIES=3
GENESYS_RECONNECT_BASE_DELAY=1000
GENESYS_RECONNECT_MAX_DELAY=30000

# 消息持久化
GENESYS_PERSISTENCE_ENABLED=true

# MongoDB
MONGODB_URI=mongodb://localhost:27017/agent_connector
```

---

## API 端点

| 端点 | 方法 | 描述 |
|------|------|------|
| `/api/v1/agent/request` | POST | 请求转人工客服 |
| `/api/v1/agent/message` | POST | 发送消息给客服 |
| `/api/v1/agent/session/{sessionId}` | DELETE | 结束会话 |
| `/api/v1/agent/session/{sessionId}/status` | GET | 获取会话状态 |
| `/api/v1/agent/genesys/status` | GET | 获取 Genesys 连接状态 |
| `/api/v1/agent/genesys/reconnect` | POST | 强制重连 |
| `/api/v1/agent/pool/stats` | GET | 获取连接池统计 |
| `/api/v1/agent/messages/stats` | GET | 获取消息持久化统计 |

---

## 架构图

```
                    ┌─────────────────────────────────────────────────────┐
                    │                  Agent Connector                     │
                    │                                                     │
┌─────────┐         │  ┌───────────────────────────────────────────────┐ │
│  用户   │────────>│  │           AgentConnectorController            │ │
│  请求   │         │  └──────────────────────┬────────────────────────┘ │
└─────────┘         │                         │                          │
                    │                         ▼                          │
                    │  ┌───────────────────────────────────────────────┐ │
                    │  │           AgentConnectorService               │ │
                    │  └──────────────────────┬────────────────────────┘ │
                    │                         │                          │
                    │            ┌────────────┴────────────┐            │
                    │            ▼                         ▼            │
                    │  ┌─────────────────────┐  ┌─────────────────────┐ │
                    │  │ GenesysClient       │  │ MessagePersistence  │ │
                    │  │ Manager             │  │ Service             │ │
                    │  │                     │  │                     │ │
                    │  │ ┌─────────────────┐ │  │ MongoDB 消息存储    │ │
                    │  │ │Notification     │ │  └─────────────────────┘ │
                    │  │ │Handler (接收)   │ │                          │
                    │  │ └─────────────────┘ │                          │
                    │  │ ┌─────────────────┐ │                          │
                    │  │ │ConversationsApi │ │                          │
                    │  │ │(发送)           │ │                          │
                    │  │ └─────────────────┘ │                          │
                    │  └──────────┬──────────┘                          │
                    │             │                                     │
                    │  ┌──────────┴──────────┐                          │
                    │  ▼                     ▼                          │
                    │ ┌──────────────┐ ┌────────────────┐               │
                    │ │Authenticator │ │Reconnection    │               │
                    │ │(SDK OAuth2)  │ │Strategy        │               │
                    │ └──────────────┘ └────────────────┘               │
                    └─────────────────┬───────────────────────────────────┘
                                      │
                    ┌─────────────────┼─────────────────┐
                    │                 │                 │
                    ▼                 ▼                 ▼
          ┌─────────────────┐ ┌─────────────────┐ ┌─────────────────┐
          │ WebSocket       │ │ HTTP REST API   │ │ OAuth2          │
          │ (接收消息)      │ │ (发送消息)      │ │ (认证)          │
          └────────┬────────┘ └────────┬────────┘ └────────┬────────┘
                   │                   │                   │
                   └───────────────────┼───────────────────┘
                                       │
                                       ▼
                          ┌─────────────────────────┐
                          │     Genesys Cloud       │
                          │  (Notification Channel) │
                          │  (Conversations API)    │
                          └─────────────────────────┘
```

---

## 关键类职责总结

| 类名 | 职责 | 关键方法 |
|------|------|----------|
| `GenesysAuthenticator` | OAuth2 认证管理 | `authenticate()`, `getApiClient()`, `invalidate()` |
| `GenesysClientManager` | 连接和消息管理核心 | `connect()`, `sendMessage()`, `registerMessageHandler()` |
| `NotificationHandler` (SDK) | WebSocket 通知处理 | `addNotificationListener()`, `sendPing()`, `disconnect()` |
| `NotificationListener` (SDK) | 消息监听接口 | `getTopic()`, `onEvent()` |
| `WebSocketListener` (SDK) | 连接状态监听 | `onWebSocketConnected()`, `onWebSocketDisconnected()` |
| `ConversationsApi` (SDK) | 消息发送 API | `postConversationsMessageMessages()` |
| `ReconnectionStrategy` | 重连策略 | `shouldRetry()`, `getNextDelay()` |
| `MessagePersistenceService` | 消息持久化 | `savePending()`, `markAsSent()`, `getMessagesForRetry()` |

---

## Genesys Platform Client SDK 使用指南

### SDK 依赖配置

```xml
<dependency>
    <groupId>com.mypurecloud</groupId>
    <artifactId>platform-client-v2</artifactId>
    <version>149.0.0</version>
</dependency>
```

### SDK 核心类

| 类名 | 包路径 | 用途 |
|------|--------|------|
| `ApiClient` | `com.mypurecloud.sdk.v2` | SDK 客户端，管理认证和 API 调用 |
| `Configuration` | `com.mypurecloud.sdk.v2` | 全局 SDK 配置 |
| `PureCloudRegionHosts` | `com.mypurecloud.sdk.v2` | Genesys 区域配置 |
| `ConversationsApi` | `com.mypurecloud.sdk.v2.api` | 会话 API |
| `NotificationsApi` | `com.mypurecloud.sdk.v2.api` | 通知 API |
| `NotificationHandler` | `com.mypurecloud.sdk.v2.extensions.notifications` | WebSocket 通知处理器 |

### 认证最佳实践

#### 1. 使用 Client Credentials OAuth2 流程

```java
// 创建 ApiClient
ApiClient apiClient = ApiClient.Builder.standard()
    .withBasePath(PureCloudRegionHosts.us_east_1)
    .build();

// 执行认证
apiClient.authorizeClientCredentials(clientId, clientSecret);

// 设置为默认客户端
Configuration.setDefaultApiClient(apiClient);
```

#### 2. 区域配置

```java
// 支持的区域
PureCloudRegionHosts.us_east_1        // 美国东部 (北弗吉尼亚)
PureCloudRegionHosts.us_west_2        // 美国西部 (俄勒冈)
PureCloudRegionHosts.eu_west_1        // 欧洲西部 (爱尔兰)
PureCloudRegionHosts.eu_west_2        // 欧洲西部 (伦敦)
PureCloudRegionHosts.ap_northeast_1   // 亚太东北 (东京)
PureCloudRegionHosts.ap_southeast_2   // 亚太东南 (悉尼)
PureCloudRegionHosts.ca_central_1     // 加拿大中部 (蒙特利尔)
```

#### 3. Token 管理

- **Token 有效期**: 约 24 小时
- **自动刷新**: SDK 内部管理 Token 刷新
- **建议**: 提前 5 分钟刷新 Token

```java
// 检查认证状态
if (!authenticator.isAuthenticated()) {
    authenticator.refreshToken();
}
```

### WebSocket 通知最佳实践

#### 1. 使用 NotificationHandler

```java
// 创建 NotificationHandler
NotificationHandler handler = NotificationHandler.Builder.standard()
    .withAutoConnect(true)
    .build();

// 获取 WebSocket 连接 URI
Channel channel = handler.getChannel();
String connectUri = channel.getConnectUri();
```

#### 2. 订阅主题

```java
// 常用订阅主题
"v2.conversations.{conversationId}.messages"    // 特定会话消息
"v2.conversations.*.messages"                   // 所有会话消息
"v2.users.{userId}.presence"                    // 用户状态
"channel.metadata"                              // 通道心跳
```

#### 3. 心跳保活

- **间隔**: 每 30 秒发送一次 Ping
- **目的**: 保持 WebSocket 连接活跃
- **超时**: 如果超过 60 秒没有响应，认为连接断开

```java
// 发送心跳
handler.sendPing();
```

### 消息发送最佳实践

#### 1. 使用 ConversationsApi

```java
ConversationsApi conversationsApi = new ConversationsApi();

// 发送消息
// conversationsApi.postConversationsMessages(conversationId, messageRequest);
```

#### 2. 消息持久化

- 发送前先持久化到数据库
- 发送成功后更新状态为 SENT
- 失败后保持 PENDING 状态，等待重连后重发

### 错误处理最佳实践

#### 1. API 错误处理

```java
try {
    // API 调用
} catch (ApiException e) {
    log.error("API error: code={}, message={}", e.getCode(), e.getMessage());

    // 根据错误代码处理
    switch (e.getCode()) {
        case 401 -> // 认证失败，刷新 Token
            authenticator.refreshToken();
        case 429 -> // 速率限制，等待后重试
            Thread.sleep(retryDelay);
        default -> // 其他错误
            throw e;
    }
}
```

#### 2. 连接错误处理

- 使用指数退避算法进行重连
- 最大重试次数建议: 3-5 次
- 重连间隔: 1s → 2s → 4s → 8s...

### 性能优化建议

1. **连接池**: 复用 WebSocket 连接，避免频繁创建
2. **批量操作**: 批量订阅主题，减少 API 调用
3. **异步处理**: 使用异步方式处理消息，避免阻塞
4. **缓存**: 缓存 Token 和常用配置

### 安全最佳实践

1. **凭据管理**:
   - 使用环境变量存储 Client ID 和 Secret
   - 不要在代码中硬编码凭据
   - 定期轮换凭据

2. **Token 保护**:
   - 不要记录完整 Token
   - Token 存储在内存中，不要持久化

3. **HTTPS**:
   - 始终使用 HTTPS 进行 API 调用
   - 使用 WSS 进行 WebSocket 连接

```yaml
# application.yml 配置示例
genesys:
  api:
    client-id: ${GENESYS_CLIENT_ID}      # 从环境变量读取
    client-secret: ${GENESYS_CLIENT_SECRET}
```

---

## 参考资源

- [Genesys Cloud Java SDK 文档](https://mypurecloud.github.io/platform-client-sdk-java/)
- [Genesys Cloud Notification Service](https://developer.mypurecloud.com/api/rest/v2/notifications/notification_service.html)
- [Genesys Cloud Developer Community](https://community.genesys.com/)
- [Genesys SDK GitHub](https://github.com/MyPureCloud/platform-client-sdk-java)
- [Maven Central - platform-client-v2](https://mvnrepository.com/artifact/com.mypurecloud/platform-client-v2)
