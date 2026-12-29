-- Messages between one parent and the teacher of one class, about one student. Messages are never changed or deleted.
CREATE TABLE conversation (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id    BIGINT      NOT NULL,
    class_id        BIGINT      NOT NULL,
    student_id      BIGINT      NOT NULL,
    parent_id       BIGINT      NOT NULL,
    teacher_id      BIGINT      NOT NULL,
    last_message_at DATETIME(6) NOT NULL,
    -- The last message that each side has seen.
    parent_read_id  BIGINT      NOT NULL DEFAULT 0,
    teacher_read_id BIGINT      NOT NULL DEFAULT 0,
    created_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_conversation_tenant UNIQUE (institute_id, id),
    CONSTRAINT uq_conversation UNIQUE (institute_id, parent_id, student_id, class_id, teacher_id),
    INDEX ix_conversation_teacher (institute_id, teacher_id, last_message_at),
    INDEX ix_conversation_date (institute_id, last_message_at),
    CONSTRAINT fk_conversation_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT fk_conversation_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id),
    CONSTRAINT fk_conversation_parent FOREIGN KEY (institute_id, parent_id) REFERENCES parent (institute_id, id),
    CONSTRAINT fk_conversation_teacher FOREIGN KEY (institute_id, teacher_id) REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE chat_message (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    institute_id    BIGINT        NOT NULL,
    conversation_id BIGINT        NOT NULL,
    sender_id       BIGINT        NOT NULL,
    text            VARCHAR(1000) NOT NULL,
    created_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_chat_message_tenant UNIQUE (institute_id, id),
    INDEX ix_chat_message_conversation (institute_id, conversation_id, id),
    INDEX ix_chat_message_sender (institute_id, sender_id, created_at),
    CONSTRAINT fk_chat_message_conversation FOREIGN KEY (institute_id, conversation_id)
        REFERENCES conversation (institute_id, id),
    CONSTRAINT fk_chat_message_sender FOREIGN KEY (institute_id, sender_id) REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
