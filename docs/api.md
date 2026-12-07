# StudyRooms API

Base URL (Docker): `http://localhost:8083`
Base URL (local backend): `http://localhost:8083`

All endpoints except register/login require:

```
Authorization: Bearer <JWT>
```

## Error format

Every error uses one JSON shape:

```json
{
  "timestamp": "2026-12-07T10:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Username already taken",
  "path": "/api/auth/register",
  "fieldErrors": {
    "password": "Password must be between 8 and 72 characters"
  }
}
```

`fieldErrors` appears only for validation errors. Status codes: `400` invalid input,
`401` missing/invalid token, `403` not a room member, `404` not found, `409` conflict,
`413` upload too large, `500` unexpected.

## Auth

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/register` | no | Create account, returns JWT |
| POST | `/api/auth/login` | no | Verify credentials, returns JWT |
| GET | `/api/auth/me` | yes | Current user profile |

**Register**

```http
POST /api/auth/register
Content-Type: application/json

{
  "username": "sara",
  "email": "sara@example.com",
  "password": "Password123!"
}
```

`201 Created`:

```json
{
  "token": "eyJhbGciOiJIUzUxMiJ9...",
  "tokenType": "Bearer",
  "expiresInMs": 86400000,
  "user": {
    "id": 1,
    "username": "sara",
    "email": "sara@example.com",
    "createdAt": "2026-12-07T09:00:00Z"
  }
}
```

Passwords are stored as BCrypt hashes and never returned. Usernames/emails are
normalized to lowercase.

## Rooms

| Method | Path | Description |
|---|---|---|
| POST | `/api/rooms` | Create a room (creator becomes a member) |
| GET | `/api/rooms` | All rooms, newest first |
| GET | `/api/rooms/mine` | Rooms the caller joined |
| GET | `/api/rooms/{roomId}` | One room |
| POST | `/api/rooms/{roomId}/join` | Join (idempotent) |
| DELETE | `/api/rooms/{roomId}/leave` | Leave (`204 No Content`) |
| GET | `/api/rooms/{roomId}/members` | Members with join date |
| POST | `/api/rooms/{roomId}/read` | Mark the room read up to the newest message (`204`) |

**Create room**

```json
{ "name": "Machine Learning", "description": "Exam prep" }
```

**Room response**

```json
{
  "id": 5,
  "name": "Machine Learning",
  "description": "Exam prep",
  "createdBy": { "id": 1, "username": "sara" },
  "createdAt": "2026-12-07T09:05:00Z",
  "type": "PUBLIC",
  "memberCount": 2,
  "joined": true,
  "unreadCount": 3
}
```

`type` is `PUBLIC` or `DIRECT`, and `joined` / `memberCount` / `unreadCount`
are computed for the calling user. `unreadCount` counts messages from other
users newer than the caller's read cursor.

## Direct messages

Direct messages are private two-member rooms. They reuse history, typing,
presence and file sharing, and are protected by the same membership checks.

| Method | Path | Description |
|---|---|---|
| GET | `/api/dm` | Conversations of the caller (newest first) |
| POST | `/api/dm/{username}` | Find or create the 1:1 conversation (idempotent) |

Direct rooms never appear in `GET /api/rooms`, and only participants can read
their history, subscribe to their topic or download their files.

## User search

| Method | Path | Description |
|---|---|---|
| GET | `/api/users?q=om` | Search usernames (minimum 2 characters, max 10 results, excludes yourself) |

## Messages

### History

```http
GET /api/rooms/{roomId}/messages?size=30
GET /api/rooms/{roomId}/messages?size=30&before=120
```

- Requires room membership.
- `size` is clamped to 1–100 (default 30).
- Cursor pagination via `before` (oldest message id of the previous page).
- `messages` is ordered **oldest → newest**, ready for the UI with the newest at the
  bottom.
- `nextCursor` is `null` when the beginning of the conversation is reached.

```json
{
  "messages": [
    {
      "id": 119,
      "roomId": 5,
      "sender": { "id": 1, "username": "sara" },
      "content": "hello",
      "createdAt": "2026-12-07T09:10:00Z",
      "type": "TEXT",
      "file": null
    }
  ],
  "hasMore": true,
  "nextCursor": 119
}
```

### Send a message

Live messages are sent over STOMP, not REST:

```
SEND /app/rooms/{roomId}/send
{ "content": "hello" }
```

The server saves the message, assigns an id, then broadcasts it to
`/topic/rooms/{roomId}`.

## Files

### Upload

```http
POST /api/rooms/{roomId}/files
Content-Type: multipart/form-data

file: <PDF | PNG | JPG, max 5 MB>
caption: "optional text"     (optional query/form field)
```

`201 Created` returns the same message shape as above with `type: "FILE"`:

```json
{
  "id": 120,
  "roomId": 5,
  "sender": { "id": 1, "username": "sara" },
  "content": "UML diagram",
  "createdAt": "2026-12-07T09:15:00Z",
  "type": "FILE",
  "file": {
    "name": "diagram.png",
    "size": 68,
    "contentType": "image/png",
    "downloadUrl": "/api/rooms/5/files/120"
  }
}
```

Limits and validation:
- Allowed: `application/pdf`, `image/png`, `image/jpeg` (`image/jpg` normalized)
- Maximum 5 MB (`413` if exceeded)
- Requires membership (`403` otherwise)

### Download

```http
GET /api/rooms/{roomId}/files/{messageId}
Authorization: Bearer <JWT>
```

Returns the file as an attachment with the original filename. Requires membership.
The React client downloads it as a blob and saves it locally, because a plain
`<a href>` cannot attach a Bearer token.

## WebSocket / STOMP

### Endpoints

| Endpoint | Transport | Use |
|---|---|---|
| `/ws` | SockJS | React app (WebSocket + fallbacks) |
| `/ws-native` | Plain WebSocket | Node clients, automated tests |

### CONNECT

```
CONNECT
Authorization: Bearer <JWT>
accept-version: 1.2

\0
```

Invalid/missing tokens receive an ERROR frame and no session.

### Destinations

| Direction | Destination | Payload |
|---|---|---|
| SUBSCRIBE | `/topic/rooms/{id}` | `ChatMessageResponse` |
| SUBSCRIBE | `/topic/rooms/{id}/presence` | `[{ "id": 1, "username": "sara" }]` |
| SUBSCRIBE | `/topic/rooms/{id}/typing` | `{ roomId, userId, username, typing }` |
| SEND | `/app/rooms/{id}/send` | `{ "content": "hello" }` |
| SEND | `/app/rooms/{id}/typing` | `{ "typing": true }` |

Non-members cannot subscribe to room topics nor send to room destinations; the
server rejects with an ERROR frame. Direct message rooms use the exact same
topics and destinations, with only two members.

### Presence semantics

- A user is online in a room while their STOMP session is subscribed to that room.
- Multiple tabs count once (deduplicated by user id).
- Disconnects remove the user and re-broadcast the list.

### Typing semantics

- Ephemeral; nothing is persisted.
- Clients throttle events; the React client sends `false` after 2.5 s of inactivity
  and clears stale indicators after ~4.5 s.

### Unread semantics

- Every room has a `room_read_states` row per user holding the last read message id.
- `POST /api/rooms/{id}/read` moves the cursor forward to the newest message (it never
  moves backwards).
- Unread counts exclude the user's own messages and reset when a member joins a room
  with existing history.
- Direct messages use the same unread mechanism.
