-- Finds the last message, and conversations with something new, without reading all messages.
ALTER TABLE conversation ADD COLUMN last_message_id BIGINT NOT NULL DEFAULT 0 AFTER last_message_at;

UPDATE conversation c SET c.last_message_id =
    (SELECT COALESCE(MAX(m.id), 0) FROM chat_message m
     WHERE m.institute_id = c.institute_id AND m.conversation_id = c.id);
