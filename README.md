# StudyRooms

A real-time chat application for students. Create a room for a subject — for example
**Machine Learning** — and chat, share files, and see who is online, instantly.

Built with **Spring Boot 3.3**, **PostgreSQL 16**, **STOMP/WebSocket** and **React + Vite**,
packaged with Docker Compose.

![Chat screenshot](docs/screenshots/chat.jpg)

## Features

- **Accounts** — register and log in with JWT; passwords hashed with BCrypt.
- **Rooms** — create, browse, join, leave; the creator becomes the first member.
- **Live chat** — messages appear instantly for everyone in the room via STOMP over SockJS.
- **History** — messages are stored in PostgreSQL; cursor-paginated history loads on open
  and when scrolling back, newest at the bottom.
- **Online users** — live per-room presence list that updates on connect/disconnect.
- **Typing indicator** — “sara is typing…” with throttling and automatic expiry.
- **File sharing** — PDF, PNG and JPG up to 5 MB; stored in a Docker volume, delivered as
  authenticated download links.
- **Direct messages** — private 1:1 conversations implemented as two-member rooms, so they
  reuse history, typing, presence and file sharing with the same security checks.
- **Unread counters** — per-room badges backed by a persisted read cursor.
- **Dark mode** — light/dark themes with a toggle, saved in the browser.
- **Security** — JWT is validated on STOMP CONNECT; subscriptions and sends are rejected
  unless the user is a member of the room.
- **Clean errors** — one JSON error shape for 400/401/403/404/409/413/500.

## Screenshots

| Sign in | Rooms |
|---|---|
| ![Login](docs/screenshots/login.jpg) | ![Rooms](docs/screenshots/rooms.jpg) |

**Live chat with presence, typing indicator and file sharing:**

![Chat](docs/screenshots/chat.jpg)

| Direct messages | Dark mode |
|---|---|
| ![Direct messages](docs/screenshots/direct.jpg) | ![Dark mode](docs/screenshots/chat-dark.jpg) |

## Architecture

```mermaid
flowchart LR
    SPA["React SPA"] -- "REST + JWT" --> API["Spring Boot API"]
    SPA -- "STOMP over SockJS" --> WS["WebSocket /ws"]
    API --> PG[("PostgreSQL 16")]
    API --> UP[("Uploads volume")]
```

Detailed diagrams (layers, message sequence, ER model, file upload flow) are in
[docs/architecture.md](docs/architecture.md).

**Message flow:** the client SENDs to `/app/rooms/{id}/send`; the server checks membership,
saves the message, **commits**, then broadcasts it to `/topic/rooms/{id}`. Broadcasting only
after commit means nobody ever sees a message that was not persisted.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 17, Spring Boot 3.3.5, Spring Web, Spring Security (JWT), Spring WebSocket (STOMP), Spring Data JPA, Flyway, Lombok, Bean Validation |
| Database | PostgreSQL 16 |
| Frontend | React 18, Vite 5, React Router 6, Axios, `@stomp/stompjs`, `sockjs-client`, plain CSS |
| Auth | JWT (HS512, JJWT 0.12), BCrypt |
| DevOps | Multi-stage Dockerfiles, nginx, Docker Compose, named volumes |
| Tests | JUnit 5, Mockito, Testcontainers (PostgreSQL), Spring `WebSocketStompClient` |

## Quick start with Docker

**Prerequisites:** Docker Desktop with Compose v2.

```powershell
git clone https://github.com/BFChoueib/studyrooms.git
cd studyrooms
Copy-Item .env.example .env
```

Edit `.env` and set at least:

```dotenv
POSTGRES_PASSWORD=choose-a-strong-password
JWT_SECRET=at-least-32-random-characters
```

Generate a JWT secret in PowerShell:

```powershell
$rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
$b = New-Object byte[] 32; $rng.GetBytes($b)
(($b | ForEach-Object { $_.ToString('x2') }) -join '')
```

Start everything:

```powershell
docker compose up --build -d
docker compose ps
```

Wait until `studyrooms-backend` and `studyrooms-postgres` are **healthy**, then open:

- App: **http://localhost:3000**
- API health: **http://localhost:8083/actuator/health**

Useful commands:

```powershell
docker compose logs -f backend      # follow API logs
docker compose restart backend      # restart the API
docker compose stop                 # stop containers, keep data
docker compose down                 # remove containers, keep named volumes
docker compose down -v              # remove containers AND delete database/uploads
```

### Ports

| Service | Host URL | Why |
|---|---|---|
| Frontend | http://localhost:3000 | |
| Backend | http://localhost:8083 | host 8080 is used by another project on this machine |
| PostgreSQL | localhost:5433 | host 5432 is used by another project |

Change `SERVER_PORT`, `FRONTEND_PORT`, `POSTGRES_PORT` and the `VITE_*` URLs in `.env`
if your machine differs. The frontend URLs are baked in at build time, so rebuild after
changing them.

### Data persistence

- `postgres_data` keeps the database across restarts and rebuilds.
- `uploads_data` keeps shared files across restarts and rebuilds.
- `docker compose down -v` is the only command that deletes both.

## Local development (without containers for the app)

**Terminal 1 — project root**

```powershell
docker compose up -d postgres
```

**Terminal 2 — backend**

```powershell
cd backend
mvn spring-boot:run
```

The backend reads the project-root `.env` automatically. Flyway creates/updates the schema.

**Terminal 3 — frontend**

```powershell
cd frontend
npm install     # first time only
npm run dev
```

Open **http://localhost:3000**. Vite reads `VITE_API_URL` / `VITE_WS_URL` from the root
`.env` (`envDir: '..'`).

## Environment variables

| Variable | Used by | Purpose |
|---|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Postgres + backend | Database credentials |
| `POSTGRES_PORT` | Compose | Host port for PostgreSQL (default 5433) |
| `SERVER_PORT` | backend / Compose | Local Spring port; also the API host port in Compose |
| `SPRING_DATASOURCE_*` | local backend | JDBC URL / credentials outside Docker |
| `JWT_SECRET` | backend | HMAC signing key, ≥ 32 characters |
| `JWT_EXPIRATION_MS` | backend | Token lifetime (default 24 h) |
| `UPLOAD_DIR` | backend | Upload folder (`./uploads` locally, `/app/uploads` in Docker) |
| `FRONTEND_URL` | backend | Allowed CORS / SockJS origin |
| `FRONTEND_PORT` | Compose | Host port for the frontend (3000) |
| `VITE_API_URL`, `VITE_WS_URL` | frontend build | Backend URLs baked into the bundle |

Never commit `.env`; only `.env.example` is tracked.

## Tests

```powershell
cd backend
mvn test
```

Docker must be running: the WebSocket integration test uses **Testcontainers** to start a
real `postgres:16-alpine`. Expected result:

```
Tests run: 18, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

What is covered:

- `AuthServiceTest` — normalization, BCrypt hashing, duplicate usernames, bad credentials.
- `RoomServiceTest` — creator auto-membership, idempotent join, leaving without membership,
  unread counts, zero-unread start on join, DM creation and self-DM rejection.
- `ChatMessageServiceTest` — membership enforcement, trimming, persistence event.
- `JwtServiceTest` — signing/verification, tampering, short-secret failure.
- `ChatWebSocketIntegrationTest` — registers two users, joins a room, connects over STOMP
  with a JWT, receives the presence update, sends a message, receives the live broadcast,
  and verifies it through the history API against real PostgreSQL.

> **Note:** Testcontainers is pinned to 1.21.4 because Docker 29 rejects the older
> Docker API version used by 1.20.

## API and WebSocket protocol

Full request/response examples are in [docs/api.md](docs/api.md).

| Area | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me` |
| Rooms | `POST /api/rooms`, `GET /api/rooms`, `GET /api/rooms/mine`, `GET /api/rooms/{id}`, `POST /api/rooms/{id}/join`, `DELETE /api/rooms/{id}/leave`, `GET /api/rooms/{id}/members`, `POST /api/rooms/{id}/read` |
| Direct messages | `GET /api/dm`, `POST /api/dm/{username}` |
| Users | `GET /api/users?q=...` |
| Messages | `GET /api/rooms/{id}/messages?size=30&before=<id>` |
| Files | `POST /api/rooms/{id}/files`, `GET /api/rooms/{id}/files/{messageId}` |

WebSocket (STOMP):

```text
CONNECT  → header: Authorization: Bearer <JWT>

SUBSCRIBE /topic/rooms/{id}            live messages
SUBSCRIBE /topic/rooms/{id}/presence   online users
SUBSCRIBE /topic/rooms/{id}/typing     typing indicators

SEND /app/rooms/{id}/send   { "content": "hello" }
SEND /app/rooms/{id}/typing { "typing": true }
```

The SockJS endpoint is `/ws`; a plain WebSocket endpoint `/ws-native` is available for
non-browser clients and tests.

## Project structure

```
studyrooms/
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/studyrooms/
│       │   ├── auth/        register/login DTOs, service, controller
│       │   ├── common/      ApiError + global exception handler
│       │   ├── config/      Spring Security configuration
│       │   ├── file/        disk storage + authenticated downloads
│       │   ├── message/     messages, history, typing, file messages
│       │   ├── room/        rooms, memberships, direct messages, unread state
│       │   ├── security/    JWT service/filter, principals
│       │   ├── user/        user entity, search, DTOs
│       │   └── websocket/   STOMP config, auth interceptor, presence
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── db/migration/ Flyway V1 + V2
│       │   └── static/ws-test.html
│       └── test/java/...    unit + WebSocket integration tests
├── frontend/
│   ├── Dockerfile
│   ├── nginx.conf
│   └── src/
│       ├── api/             Axios client + error helper
│       ├── auth/            AuthContext
│       ├── components/      Navbar, ProtectedRoute, AuthShell, ThemeToggle
│       ├── pages/           Login, Register, Rooms, Chat
│       ├── theme.js         dark/light persistence
│       └── styles.css
├── docs/
│   ├── api.md
│   ├── architecture.md
│   └── screenshots/
├── docker-compose.yml
├── .env.example
└── README.md
```

## Security notes

- Passwords are BCrypt hashes; the hash is never exposed by the API.
- JWTs are stateless, signed with a secret from the environment, and expire after 24 h.
- The WebSocket handshake is public, but **CONNECT requires a valid JWT**; every
  SUBSCRIBE/SEND is checked against room membership and an allow-list of destinations.
- The sender identity comes from the authenticated session, not from the payload.
- Downloads require membership; files are served as attachments with `nosniff`.
- Uploads are limited to PDF/PNG/JPG, capped at 5 MB, and stored under UUID names.
  Paths are normalized and cannot escape the upload directory.
- CORS/SockJS origins are restricted to the configured frontend URL.

For a production deployment, also use HTTPS/WSS, move tokens to httpOnly cookies or a
BFF, add rate limiting, malware scanning for uploads, and rotate secrets.

## What I learned

- **WebSocket is not a different app — it is a different transport.** REST still handles
  auth, rooms and history; a long-lived STOMP connection only carries events that must
  arrive instantly.
- **STOMP sessions do not share Spring Security's request context.** The JWT has to be
  validated on the CONNECT frame, and the resulting principal must be attached to the
  session so SUBSCRIBE/SEND frames can be authorized.
- **Broadcast after commit** prevents a classic bug: showing a message that the database
  rejected. Spring's `@TransactionalEventListener(AFTER_COMMIT)` makes this clean.
- **Cursor pagination** (`id < before`) is much more reliable than page offsets in a live
  chat where new rows keep arriving.
- **Presence is session state, not user state.** Tracking sessions and deduplicating by
  user gives correct behaviour with multiple tabs and unexpected disconnects.
- **Docker volumes need explicit ownership handling.** The backend image starts as root,
  fixes `/app/uploads`, then drops to a non-root user with `su-exec`.
- **A browser cannot put a JWT on a download link.** Fetching the file as a blob with Axios
  and saving it with an object URL solves that without weakening the API.
- **Testcontainers catches integration mistakes** that mocks never will — and Docker API
  compatibility matters: newer Docker versions require newer client libraries.
- **Modelling DMs as private rooms** was the most valuable shortcut: history, presence,
  typing, files and WebSocket authorization all worked without new code, and membership
  checks kept conversations private.
- **Unread counts should be a read cursor, not a counter.** Storing `last_read_message_id`
  and computing unread on demand is resilient, and a single `greatest(existing, incoming)`
  upsert stops delayed requests from moving the cursor backwards.
- **Dark mode is a design-system test.** Moving colors into CSS variables and checking
  specificity (my own message bubbles initially lost their accent background) exposed
  assumptions that a light-only UI hides.

## Roadmap

- [x] Phase 0 — skeleton
- [x] Phase 1 — backend base + PostgreSQL + Flyway
- [x] Phase 2 — JWT authentication
- [x] Phase 3 — rooms REST API
- [x] Phase 4 — STOMP WebSocket chat
- [x] Phase 5 — persisted, paginated history
- [x] Phase 6 — React frontend
- [x] Phase 7 — presence, typing, file sharing
- [x] Phase 8 — Docker, docs, tests
- [x] Phase 9 (bonus) — private messages, unread counters, dark mode

## Definition of done

- `docker compose up --build` starts PostgreSQL, backend and frontend.
- The app is reachable at http://localhost:3000.
- Two browser windows with different users can chat live in the same room.
- Messages survive a page refresh **and** container restarts (`docker compose down` + `up`).
- Uploaded files survive restarts.
- `mvn test` passes.

---

Educational project. Built step by step while learning Spring Boot, WebSocket/STOMP and Docker.
