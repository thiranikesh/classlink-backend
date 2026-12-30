-- Absences (ATT-7 to ATT-10), messages about late fees, and locks at the door (ATT-16 to ATT-18).

-- A student who did not come has a record too, without a time.
ALTER TABLE attendance
    MODIFY arrived_at DATETIME(6) NULL,
    MODIFY method     VARCHAR(20) NULL,
    MODIFY marked_by  BIGINT      NULL,
    ADD COLUMN reason VARCHAR(300) NULL AFTER marked_by;

-- A class date is deleted only when nobody has arrived. Excuses for it then go too.
ALTER TABLE attendance DROP FOREIGN KEY fk_attendance_session;
ALTER TABLE attendance
    ADD CONSTRAINT fk_attendance_session FOREIGN KEY (institute_id, session_id)
        REFERENCES class_session (institute_id, id) ON DELETE CASCADE;

-- Empty until absences were marked. Classes before this change are never checked.
ALTER TABLE class_session
    ADD COLUMN absence_check VARCHAR(20) NULL,
    ADD INDEX ix_class_session_check (institute_id, absence_check, starts_at);
-- Class times are those of Sri Lanka, whatever the time zone of the database is.
UPDATE class_session SET absence_check = 'DONE' WHERE starts_at < CONVERT_TZ(UTC_TIMESTAMP(), '+00:00', '+05:30');

ALTER TABLE fee_record
    ADD COLUMN reminders   INT  NOT NULL DEFAULT 0,
    ADD COLUMN reminded_on DATE NULL;

-- The office let a locked student in. It works for that day, and absences before it no longer count.
CREATE TABLE door_pass (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id BIGINT       NOT NULL,
    student_id   BIGINT       NOT NULL,
    given_at     DATETIME(6)  NOT NULL,
    given_by     BIGINT       NOT NULL,
    reason       VARCHAR(300) NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_door_pass_tenant UNIQUE (institute_id, id),
    INDEX ix_door_pass_student (institute_id, student_id, given_at),
    CONSTRAINT fk_door_pass_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id),
    CONSTRAINT fk_door_pass_giver FOREIGN KEY (institute_id, given_by) REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

ALTER TABLE institute_setting
    ADD COLUMN absence_sms_enabled      BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN late_payment_sms_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN fee_lock_enabled         BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN fee_lock_days            INT     NOT NULL DEFAULT 7,
    ADD COLUMN absence_lock_enabled     BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN absence_lock_count       INT     NOT NULL DEFAULT 3;
