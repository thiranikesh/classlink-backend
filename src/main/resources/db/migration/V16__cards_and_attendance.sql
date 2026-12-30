-- Student cards, arrivals and leaving (STU-7, ATT-1 to ATT-5).

-- The generated columns are empty for a revoked card, so only working cards must be unique.
CREATE TABLE student_card (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id   BIGINT      NOT NULL,
    student_id     BIGINT      NOT NULL,
    token          VARCHAR(32) NOT NULL,
    revoked_at     DATETIME(6) NULL,
    created_at     DATETIME(6) NOT NULL,
    active_token   VARCHAR(32) AS (IF(revoked_at IS NULL, token, NULL)) VIRTUAL,
    active_student BIGINT      AS (IF(revoked_at IS NULL, student_id, NULL)) VIRTUAL,
    PRIMARY KEY (id),
    CONSTRAINT uq_student_card_tenant UNIQUE (institute_id, id),
    CONSTRAINT uq_student_card_token UNIQUE (institute_id, active_token),
    CONSTRAINT uq_student_card_student UNIQUE (institute_id, active_student),
    INDEX ix_student_card_student (institute_id, student_id),
    CONSTRAINT fk_student_card_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- One row for a student who arrived. Times are local, like those in class_session.
CREATE TABLE attendance (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    session_id   BIGINT      NOT NULL,
    student_id   BIGINT      NOT NULL,
    status       VARCHAR(20) NOT NULL,
    arrived_at   DATETIME(6) NOT NULL,
    left_at      DATETIME(6) NULL,
    method       VARCHAR(20) NOT NULL,
    marked_by    BIGINT      NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_attendance_tenant UNIQUE (institute_id, id),
    CONSTRAINT uq_attendance_student UNIQUE (institute_id, session_id, student_id),
    INDEX ix_attendance_student (institute_id, student_id, arrived_at),
    CONSTRAINT fk_attendance_session FOREIGN KEY (institute_id, session_id) REFERENCES class_session (institute_id, id),
    CONSTRAINT fk_attendance_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id),
    CONSTRAINT fk_attendance_marker FOREIGN KEY (institute_id, marked_by) REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

ALTER TABLE institute_setting
    ADD COLUMN arrival_sms_enabled   BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN departure_sms_enabled BOOLEAN NOT NULL DEFAULT TRUE;
