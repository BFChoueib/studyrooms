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
- [ ] Phase 1 - Backend base + database schema
- [ ] Phase 2 - Authentication
- [ ] Phase 3 - Rooms REST API
- [ ] Phase 4 - WebSocket live messaging
- [ ] Phase 5 - Message history
- [ ] Phase 6 - React frontend
- [ ] Phase 7 - Presence, typing, files
- [ ] Phase 8 - Docker + tests + docs
- [ ] Phase 9 - Bonus features

## Getting started

Setup instructions will be added in Phase 8 (and incrementally in each phase's summary).
