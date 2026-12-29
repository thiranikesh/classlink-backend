-- Cancelled and moved classes (CLS-9). The original time and hall are kept only when a class is moved.
ALTER TABLE class_session
    ADD COLUMN original_starts_at DATETIME NULL AFTER ends_at,
    ADD COLUMN original_ends_at DATETIME NULL AFTER original_starts_at,
    ADD COLUMN original_hall_id BIGINT NULL AFTER original_ends_at,
    ADD INDEX ix_class_session_original (institute_id, original_starts_at),
    ADD CONSTRAINT fk_class_session_original_hall FOREIGN KEY (institute_id, original_hall_id)
        REFERENCES hall (institute_id, id);
