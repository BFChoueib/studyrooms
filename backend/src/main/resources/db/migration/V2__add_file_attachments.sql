-- ============================================================
-- V2: file attachments on messages
-- Text messages keep type = 'TEXT' and all file_* columns null.
-- ============================================================

ALTER TABLE messages
    ADD COLUMN message_type       VARCHAR(20)  NOT NULL DEFAULT 'TEXT',
    ADD COLUMN file_name          VARCHAR(255),
    ADD COLUMN file_stored_name   VARCHAR(255),
    ADD COLUMN file_size          BIGINT,
    ADD COLUMN file_content_type  VARCHAR(100);

ALTER TABLE messages
    ADD CONSTRAINT ck_messages_type CHECK (message_type IN ('TEXT', 'FILE'));

-- Only file messages may have file metadata.
ALTER TABLE messages
    ADD CONSTRAINT ck_messages_file_fields CHECK (
        (message_type = 'TEXT' AND file_stored_name IS NULL)
        OR (message_type = 'FILE' AND file_stored_name IS NOT NULL)
    );
