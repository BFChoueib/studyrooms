-- ============================================================
-- V3: direct messages and per-room unread state
-- ============================================================

-- PUBLIC rooms appear in the rooms list; DIRECT rooms are 1:1 conversations.
ALTER TABLE rooms
    ADD COLUMN room_type  VARCHAR(20) NOT NULL DEFAULT 'PUBLIC',
    ADD COLUMN direct_key VARCHAR(64);

ALTER TABLE rooms
    ADD CONSTRAINT ck_rooms_type CHECK (room_type IN ('PUBLIC', 'DIRECT'));

-- One row per pair of users ("minId:maxId"), so a DM room cannot be duplicated.
ALTER TABLE rooms
    ADD CONSTRAINT uq_rooms_direct_key UNIQUE (direct_key);

-- Tracks how far each member has read, for unread badges.
CREATE TABLE room_read_states (
    id                    BIGSERIAL   PRIMARY KEY,
    room_id               BIGINT      NOT NULL,
    user_id               BIGINT      NOT NULL,
    last_read_message_id  BIGINT,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_room_read_states_room FOREIGN KEY (room_id)
        REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_room_read_states_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_room_read_states_room_user UNIQUE (room_id, user_id)
);

CREATE INDEX idx_room_read_states_user ON room_read_states (user_id);
