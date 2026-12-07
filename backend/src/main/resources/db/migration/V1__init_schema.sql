-- ============================================================
-- V1: initial StudyRooms schema
-- Flyway runs this file once, in order, and records it in
-- flyway_schema_history. Never edit an applied migration:
-- create V2__...sql for changes.
-- ============================================================

-- ---------- users ----------
CREATE TABLE users (
    id            BIGSERIAL    PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,          -- BCrypt hash (60 chars), never plain text
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT uq_users_email    UNIQUE (email)
);

-- ---------- rooms ----------
CREATE TABLE rooms (
    id          BIGSERIAL    PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    created_by  BIGINT       NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_rooms_created_by FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_rooms_created_at ON rooms (created_at DESC);

-- ---------- room_members (join table with its own id) ----------
CREATE TABLE room_members (
    id        BIGSERIAL   PRIMARY KEY,
    room_id   BIGINT      NOT NULL,
    user_id   BIGINT      NOT NULL,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_room_members_room FOREIGN KEY (room_id)
        REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_room_members_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    -- A user can join a room only once.
    CONSTRAINT uq_room_members_room_user UNIQUE (room_id, user_id)
);

-- Used to list "my rooms" and to check membership quickly.
CREATE INDEX idx_room_members_user ON room_members (user_id);

-- ---------- messages ----------
CREATE TABLE messages (
    id         BIGSERIAL    PRIMARY KEY,
    room_id    BIGINT       NOT NULL,
    sender_id  BIGINT       NOT NULL,
    content    VARCHAR(4000) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_messages_room FOREIGN KEY (room_id)
        REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_messages_sender FOREIGN KEY (sender_id)
        REFERENCES users (id) ON DELETE CASCADE
);

-- Covers history pagination: newest messages first for a given room.
CREATE INDEX idx_messages_room_created ON messages (room_id, created_at DESC, id DESC);
