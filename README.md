# StudyRooms

A real-time chat app for students. Create or join rooms by subject (for example
"Machine Learning") and chat live with other students.

## Tech stack

| Layer    | Technology |
| -------- | ---------- |
| Backend  | Java 17, Spring Boot 3.3.x, Spring Web, Spring Security (JWT), Spring WebSocket (STOMP), Spring Data JPA, Flyway, Lombok, Validation |
| Database | PostgreSQL 16 |
| Frontend | React + Vite, React Router, @stomp/stompjs, sockjs-client, Axios |
| DevOps   | Docker, Docker Compose |
| Tests    | JUnit 5, Mockito |

## Project structure

```
studyrooms/
  backend/    Spring Boot API + WebSocket server
  frontend/   React + Vite single-page app
  docs/       Architecture diagram, API list
  docker-compose.yml
  .env.example
  README.md
```

## Status

- [x] Phase 0 - Project skeleton
- [x] Phase 1 - Backend base + database schema
- [x] Phase 2 - Authentication
- [x] Phase 3 - Rooms REST API
- [x] Phase 4 - WebSocket live messaging
- [x] Phase 5 - Message history
- [x] Phase 6 - React frontend
- [x] Phase 7 - Presence, typing, files
- [ ] Phase 8 - Docker + tests + docs
- [ ] Phase 9 - Bonus features

## Local development (Phase 1 and later)

### Ports

| Service | Local address |
| ------- | ------------- |
| Frontend | http://localhost:3000 |
| Backend | http://localhost:8083 |
| PostgreSQL | localhost:5433 |

Ports 5432 and 8080 are already used by another project on this machine, so
StudyRooms uses 5433 for PostgreSQL and 8083 for the backend.

### 1. Create your local environment file

The real `.env` is git-ignored. Create it once from the example:

```powershell
Copy-Item .env.example .env
```

Then edit `.env` and set a strong `POSTGRES_PASSWORD` and a long random
`JWT_SECRET` (at least 32 characters). You can generate a secret with:

```powershell
$rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
$b = New-Object byte[] 32; $rng.GetBytes($b)
(($b | ForEach-Object { $_.ToString('x2') }) -join '')
```

The backend reads `.env` automatically at startup (`spring.config.import` in
`application.yml`), so no extra tooling is needed.

### 2. Start PostgreSQL only

```powershell
docker compose up -d postgres
docker compose ps
```

Wait until the status is `healthy`.

### 3. Run the backend

```powershell
cd backend
mvn spring-boot:run
```

On the first start Flyway creates `users`, `rooms`, `room_members`, `messages`
and `flyway_schema_history`.

### 4. Verify

- Health + DB check: http://localhost:8083/actuator/health
- WebSocket demo page: http://localhost:8083/ws-test.html
- Shared files are written to `backend/uploads/` in local development
  (PDF, PNG or JPG, maximum 5 MB). Docker uses a named volume instead.
- List tables:
  ```powershell
  docker exec studyrooms-postgres psql -U studyrooms -d studyrooms -c "\dt"
  ```

### 5. Run the frontend

Open a **new PowerShell terminal** in `D:\projects\chat_room\studyrooms\frontend`:

```powershell
npm install        # first time only
npm run dev
```

Open **http://localhost:3000**. Vite reads `VITE_API_URL` and `VITE_WS_URL` from the
root `.env` (configured with `envDir: '..'`).

Register a user, create a room, and open it. Open a second browser window (or
incognito) with a different user to see messages arrive live.

### Useful commands

```powershell
docker compose stop postgres      # stop the database, keep the data
docker compose down               # remove containers, keep the named volume
docker compose down -v            # remove containers AND delete all data
```

## Getting started

The full setup (Docker-based, one command) is documented in Phase 8.
Until then, follow the local development steps above.
