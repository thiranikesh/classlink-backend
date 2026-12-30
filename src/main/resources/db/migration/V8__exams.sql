-- Exams and marks (EXM-1 to EXM-9). Grades and ranks are calculated, so they are not stored.
CREATE TABLE exam (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id   BIGINT       NOT NULL,
    class_id       BIGINT       NOT NULL,
    title          VARCHAR(100) NOT NULL,
    exam_date      DATE         NOT NULL,
    total_marks    INT          NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    published_at   DATETIME(6)  NULL,
    marks_saved_at DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_exam_tenant UNIQUE (institute_id, id),
    INDEX ix_exam_class (institute_id, class_id, exam_date),
    CONSTRAINT fk_exam_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT ck_exam_total CHECK (total_marks > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- A student has marks or was absent, never both. A student without a row has not been marked yet.
CREATE TABLE exam_mark (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    institute_id BIGINT        NOT NULL,
    exam_id      BIGINT        NOT NULL,
    student_id   BIGINT        NOT NULL,
    marks        DECIMAL(6, 2) NULL,
    absent       BOOLEAN       NOT NULL,
    created_at   DATETIME(6)   NOT NULL,
    updated_at   DATETIME(6)   NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_exam_mark_student UNIQUE (institute_id, exam_id, student_id),
    INDEX ix_exam_mark_student (institute_id, student_id),
    CONSTRAINT fk_exam_mark_exam FOREIGN KEY (institute_id, exam_id) REFERENCES exam (institute_id, id),
    CONSTRAINT fk_exam_mark_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id),
    CONSTRAINT ck_exam_mark_value CHECK (absent = (marks IS NULL)),
    CONSTRAINT ck_exam_mark_positive CHECK (marks IS NULL OR marks >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
