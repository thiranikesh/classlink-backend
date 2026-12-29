-- Off at first: the owner decides whether students may use the AI.
ALTER TABLE institute_setting ADD COLUMN student_ai_enabled BOOLEAN NOT NULL DEFAULT FALSE AFTER attendance_alert_rate;

-- Questions students asked the AI, with its answer and the teacher's correction. Only answered requests are saved.
CREATE TABLE student_question (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    institute_id BIGINT        NOT NULL,
    class_id     BIGINT        NOT NULL,
    student_id   BIGINT        NOT NULL,
    question     VARCHAR(500)  NOT NULL,
    kind         VARCHAR(20)   NOT NULL,
    answer       TEXT          NULL,
    reported_at  DATETIME(6)   NULL,
    correction   VARCHAR(2000) NULL,
    corrected_at DATETIME(6)   NULL,
    created_at   DATETIME(6)   NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_student_question_tenant UNIQUE (institute_id, id),
    INDEX ix_student_question_student (institute_id, student_id, created_at),
    INDEX ix_student_question_class (institute_id, class_id, created_at),
    CONSTRAINT fk_student_question_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT fk_student_question_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
