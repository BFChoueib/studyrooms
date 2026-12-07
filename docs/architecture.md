# StudyRooms architecture

## System overview

```mermaid
flowchart LR
    subgraph Browser["Browser"]
        SPA["React + Vite SPA\n(auth, rooms, chat)"]
    end

    subgraph Docker["Docker Compose"]
        FE["Frontend container\nnginx :80 → host :3000"]
        BE["Backend container\nSpring Boot :8080 → host :8083"]
        DB[("PostgreSQL 16\nnamed volume")]
        VOL[("Uploads volume\n/app/uploads")]
    end

    SPA -- "REST /api/** (JSON + JWT)" --> BE
    SPA -- "STOMP over SockJS /ws" --> BE
    SPA -. "static files" .-> FE
    BE -- "JPA / Flyway" --> DB
    BE -- "PDF / PNG / JPG" --> VOL
```

- The **frontend** is a static React bundle served by nginx. It talks directly to the
  backend on `http://localhost:8083`.
- The **backend** is a stateless Spring Boot API. REST handles auth, rooms, history,
  uploads and downloads; WebSocket/STOMP handles live messages, presence and typing.
- **PostgreSQL** stores users, rooms, memberships and messages (including file metadata).
- **Uploads** are stored on a Docker volume, never in the database.

## Backend layers

```mermaid
flowchart TB
    C["Controllers\nREST + @MessageMapping"] --> S["Services\nbusiness rules + transactions"]
    S --> R["Repositories\nSpring Data JPA"]
    S --> F["FileStorageService\ndisk"]
    S --> P["ApplicationEventPublisher"]
    P --> L["@TransactionalEventListener\nAFTER_COMMIT broadcast"]
    L --> T["SimpMessagingTemplate\n/topic/rooms/**"]
    R --> DB[(PostgreSQL)]

    subgraph Security
        JWT["JwtAuthenticationFilter (REST)"]
        STOMP["StompAuthChannelInterceptor\nCONNECT + SUBSCRIBE/SEND"]
        MS["Membership checks"]
    end

    JWT --> C
    STOMP --> C
    STOMP --> MS
```

## Sending a message (sequence)

```mermaid
sequenceDiagram
    participant A as Alice (browser)
    participant B as Bob (browser)
    participant API as ChatMessageController
    participant S as ChatMessageService
    participant DB as PostgreSQL
    participant BR as Broker

    A->>BR: STOMP SEND /app/rooms/5/send
    BR->>API: @MessageMapping (principal = Alice)
    API->>S: sendMessage(roomId, sender, content)
    S->>S: check membership
    S->>DB: INSERT message
    DB-->>S: id + createdAt
    S->>S: COMMIT
    S--)BR: MessageCreatedEvent (AFTER_COMMIT)
    BR-->>A: MESSAGE /topic/rooms/5
    BR-->>B: MESSAGE /topic/rooms/5
```

Why broadcast after commit: a subscriber must never receive a message that was not
saved. A failed insert also means no broadcast.

## WebSocket security

1. The HTTP handshake (`/ws/**`) is public.
2. The client sends `Authorization: Bearer <JWT>` in the STOMP **CONNECT** frame.
3. `StompAuthChannelInterceptor` verifies the signature/expiry and attaches an
   `AuthenticatedUser` principal to the session.
4. Every **SUBSCRIBE** and **SEND** is matched against allowed destinations and the
   user's room membership. Other destinations are rejected.
5. The sender identity always comes from the authenticated principal, never from the
   message payload.

```
SUBSCRIBE  /topic/rooms/{id}            -> chat messages
SUBSCRIBE  /topic/rooms/{id}/presence   -> online user list
SUBSCRIBE  /topic/rooms/{id}/typing     -> typing indicators
SEND       /app/rooms/{id}/send         -> { "content": "..." }
SEND       /app/rooms/{id}/typing       -> { "typing": true }
```

## Data model

```mermaid
erDiagram
    users ||--o{ rooms : creates
    users ||--o{ room_members : joins
    rooms ||--o{ room_members : has
    users ||--o{ messages : sends
    rooms ||--o{ messages : contains
    users ||--o{ room_read_states : reads
    rooms ||--o{ room_read_states : tracks

    users {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        timestamptz created_at
    }
    rooms {
        bigint id PK
        varchar name
        varchar description
        varchar room_type
        varchar direct_key UK
        bigint created_by FK
        timestamptz created_at
    }
    room_members {
        bigint id PK
        bigint room_id FK
        bigint user_id FK
        timestamptz joined_at
    }
    room_read_states {
        bigint id PK
        bigint room_id FK
        bigint user_id FK
        bigint last_read_message_id
        timestamptz updated_at
    }
    messages {
        bigint id PK
        bigint room_id FK
        bigint sender_id FK
        varchar content
        varchar message_type
        varchar file_name
        varchar file_stored_name
        bigint file_size
        varchar file_content_type
        timestamptz created_at
    }
```

Indexes: `messages (room_id, created_at DESC, id DESC)` and
`room_members (user_id)`. A unique constraint on `(room_id, user_id)` prevents
duplicate joins. `direct_key` ("minUserId:maxUserId") is unique, so a pair of users
can only have one DM room.

## Direct messages and unread counts

- A **direct message is a private room** with `room_type = DIRECT` and exactly two
  members. It reuses the chat topic, WebSocket authorization, history, presence, typing
  and file sharing without duplicating any of that logic.
- `direct_key = minUserId:maxUserId` makes `POST /api/dm/{username}` idempotent.
- Direct rooms are hidden from the public room list and from non-participants.
- `room_read_states.last_read_message_id` stores how far each user has read.
  Unread = messages newer than the cursor, excluding the user's own messages.
- Marking read uses a single upsert with `greatest(existing, incoming)` so a delayed
  request can never move the cursor backwards.
- Joining a room with existing history sets the cursor to the latest message, so new
  members start at zero unread.

## Presence and typing

- Presence is **session-based**: `SessionSubscribeEvent` adds a session to a room,
  `SessionDisconnectEvent` removes it. Users are deduplicated, so two tabs count once.
- The online list is broadcast to `/topic/rooms/{id}/presence` on every change.
- Typing indicators are ephemeral and broadcast to `/topic/rooms/{id}/typing`.
  Clients throttle them, and stale flags expire automatically.

## File upload flow

```mermaid
sequenceDiagram
    participant A as Browser
    participant API as RoomFileController
    participant S as ChatMessageService
    participant FS as FileStorageService
    participant DB as PostgreSQL
    participant BR as Broker

    A->>API: POST /api/rooms/5/files (multipart)
    API->>S: sendFileMessage(...)
    S->>S: check membership + type + size
    S->>FS: store(file)
    FS-->>S: UUID filename on disk
    S->>DB: INSERT message (type=FILE, metadata)
    S--)BR: AFTER_COMMIT broadcast
    BR-->>A: file message with download URL
```

Downloads go through `GET /api/rooms/{id}/files/{messageId}` which checks membership
and returns the file as an attachment. UUID filenames prevent path traversal and
overwriting other users' files.
