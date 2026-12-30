-- Online multiple-choice tests (TST-1 to TST-8). The marks are saved as an exam after the test closes.
CREATE TABLE online_test (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id BIGINT       NOT NULL,
    class_id     BIGINT       NOT NULL,
    title        VARCHAR(100) NOT NULL,
    opens_at     DATETIME(6)  NOT NULL,
    closes_at    DATETIME(6)  NOT NULL,
    minutes      INT          NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    exam_id      BIGINT       NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_online_test_tenant UNIQUE (institute_id, id),
    CONSTRAINT uq_online_test_exam UNIQUE (institute_id, exam_id),
    INDEX ix_online_test_class (institute_id, class_id, opens_at),
    INDEX ix_online_test_marking (status, exam_id, closes_at),
    CONSTRAINT fk_online_test_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT fk_online_test_exam FOREIGN KEY (institute_id, exam_id) REFERENCES exam (institute_id, id),
    CONSTRAINT ck_online_test_times CHECK (closes_at > opens_at),
    CONSTRAINT ck_online_test_minutes CHECK (minutes > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- The options are a JSON list of texts, and correct_option is a place in it, from 0.
CREATE TABLE test_question (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    institute_id   BIGINT        NOT NULL,
    test_id        BIGINT        NOT NULL,
    position       INT           NOT NULL,
    text           VARCHAR(1000) NOT NULL,
    options        JSON          NOT NULL,
    correct_option INT           NOT NULL,
    marks          INT           NOT NULL,
    explanation    VARCHAR(1000) NULL,
    created_at     DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_test_question_tenant UNIQUE (institute_id, id),
    INDEX ix_test_question_test (institute_id, test_id, position),
    CONSTRAINT fk_test_question_test FOREIGN KEY (institute_id, test_id) REFERENCES online_test (institute_id, id),
    CONSTRAINT ck_test_question_marks CHECK (marks > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE test_attempt (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    test_id      BIGINT      NOT NULL,
    student_id   BIGINT      NOT NULL,
    started_at   DATETIME(6) NOT NULL,
    submitted_at DATETIME(6) NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_test_attempt_tenant UNIQUE (institute_id, id),
    CONSTRAINT uq_test_attempt_student UNIQUE (institute_id, test_id, student_id),
    INDEX ix_test_attempt_student (institute_id, student_id),
    CONSTRAINT fk_test_attempt_test FOREIGN KEY (institute_id, test_id) REFERENCES online_test (institute_id, id),
    CONSTRAINT fk_test_attempt_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE test_answer (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    attempt_id   BIGINT      NOT NULL,
    question_id  BIGINT      NOT NULL,
    choice       INT         NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_test_answer_question UNIQUE (institute_id, attempt_id, question_id),
    CONSTRAINT fk_test_answer_attempt FOREIGN KEY (institute_id, attempt_id) REFERENCES test_attempt (institute_id, id),
    CONSTRAINT fk_test_answer_question FOREIGN KEY (institute_id, question_id) REFERENCES test_question (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
