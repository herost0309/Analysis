# Chat Platform MVP

Multi-region chat platform with AI Bot integration and human agent support.

## Architecture

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              AWS 基础设施                                    │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│   客户端 (Web/Mobile)                                                       │
│         │                                                                   │
│         │ WSS协议                                                           │
│         ▼                                                                   │
│   ┌──────────┐     ┌──────────┐                                            │
│   │ WS服务    │────►│ Auth服务  │ (JWT/OAuth 2.0鉴权)                       │
│   │ (网关层)  │     └──────────┘                                            │
│   └────┬─────┘                                                              │
│        │                                                                    │
│        │ 消息入队                                                           │
│        ▼                                                                    │
│   ┌──────────┐                                                              │
│   │ AWS SQS  │ (消息队列)                                                   │
│   └────┬─────┘                                                              │
│        │                                                                    │
│        ▼                                                                    │
│   ┌──────────┐     ┌──────────┐     ┌──────────┐                          │
│   │ CE服务    │────►│ AI Bot   │────►│ WS服务    │ (回调回传客户端)         │
│   │ (业务处理) │     └──────────┘     └──────────┘                          │
│   └────┬─────┘                                                              │
│        │ NLU判断需要转人工                                                  │
│        ▼                                                                    │
│   ┌──────────┐     ┌──────────┐                                            │
│   │ AC服务    │────►│ Genesys  │ (WSS连接)                                  │
│   │ (人工接入) │     └──────────┘                                            │
│   └──────────┘                                                              │
│                                                                             │
│   ┌──────────┐                                                              │
│   │ CH服务    │ ────► 数据中心 (数据分析)                                   │
│   │ (消息通道) │                                                             │
│   └──────────┘                                                              │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

## Services

| Service | Port | Description |
|---------|------|-------------|
| **gateway-service** | 8080 | WebSocket gateway with STOMP protocol |
| **auth-service** | 8081 | JWT token management and authentication |
| **config-service** | 8082 | Configuration management, user preferences |
| **conversation-service** | 8083 | Conversation engine, AI Bot integration |
| **ch-service** | 8084 | Chat history persistence and sync |
| **agent-connector** | 8085 | Genesys connection, human agent routing |

## Technology Stack

- **Framework**: Spring Boot 3.2.x
- **WebSocket**: Spring WebSocket (STOMP)
- **Security**: Spring Security + JWT
- **Message Queue**: AWS SQS
- **Cache**: ElastiCache Redis
- **Database**: DocumentDB (MongoDB compatible)
- **Encryption**: AWS KMS

## Quick Start

### Prerequisites
- Java 17+
- Maven 3.8+
- Docker & Docker Compose

### Local Development

```bash
# Start infrastructure services
docker-compose up -d redis mongodb localstack

# Build all services
./mvnw clean install

# Run services (in separate terminals)
./mvnw spring-boot:run -pl auth-service
./mvnw spring-boot:run -pl config-service
./mvnw spring-boot:run -pl gateway-service
./mvnw spring-boot:run -pl conversation-service
./mvnw spring-boot:run -pl ch-service
./mvnw spring-boot:run -pl agent-connector
```

### Run All Services with Docker Compose

```bash
docker-compose up -d
```

## API Endpoints

### Auth Service (8081)
- `POST /api/v1/auth/login` - User login
- `POST /api/v1/auth/register` - User registration
- `POST /api/v1/auth/refresh` - Refresh token
- `POST /api/v1/auth/validate` - Validate token
- `POST /api/v1/auth/logout` - Logout

### Config Service (8082)
- `GET /api/v1/config/preferences` - Get user preferences
- `PUT /api/v1/config/preferences` - Update user preferences
- `GET /api/v1/config/tenant` - Get tenant config
- `PUT /api/v1/config/tenant` - Update tenant config
- `GET /api/v1/config/merged` - Get merged config

### Gateway Service (8080)
- `WS /ws` - WebSocket endpoint (STOMP)

### Conversation Service (8083)
- Internal service (SQS consumer)

### CH Service (8084)
- `GET /api/v1/history/session/{sessionId}` - Get session messages
- `GET /api/v1/history/message/{messageId}` - Get single message
- `DELETE /api/v1/history/session/{sessionId}` - Delete session messages

### Agent Connector (8085)
- `POST /api/v1/agent/request` - Request agent transfer
- `POST /api/v1/agent/message` - Send message to agent
- `DELETE /api/v1/agent/session/{sessionId}` - End agent session
- `GET /api/v1/agent/session/{sessionId}/status` - Get session status

## WebSocket Usage

```javascript
// Connect to WebSocket
const socket = new SockJS('http://localhost:8080/ws');
const stompClient = Stomp.over(socket);

stompClient.connect({
  'Authorization': 'Bearer <your-jwt-token>'
}, function(frame) {
  // Subscribe to conversation messages
  stompClient.subscribe('/topic/conversation.<session-id>', function(message) {
    console.log('Received:', JSON.parse(message.body));
  });

  // Send a message
  stompClient.send('/app/chat.sendMessage', {}, JSON.stringify({
    content: 'Hello, I need help!'
  }));
});
```

## Multi-Region Configuration

The platform supports multi-region deployment with region-specific configurations:

| Region | Profile | Default Bot |
|--------|---------|-------------|
| China | cn-north-1 | Qwen/通义千问 |
| US | us-east-1 | OpenAI GPT-4o |
| EU | eu-west-1 | Claude 3 |

Set the region via environment variable:
```bash
export AWS_REGION=us-east-1
```

## Project Structure

```
chat-platform/
├── pom.xml                    # Parent POM
├── common/                    # Shared utilities, DTOs, exceptions
├── auth-service/             # Authentication service
├── config-service/           # Configuration management service
├── gateway-service/          # WebSocket gateway
├── conversation-service/     # Conversation processing service
├── agent-connector/          # Genesys agent connector
├── ch-service/               # Chat history service
└── docker-compose.yml        # Docker Compose configuration
```

## License

MIT License
