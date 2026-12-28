-- Students, parents and the links between them (STU-1 to STU-4).
-- Composite foreign keys stop links between two institutes (TEN-7).

-- The last number used for a student ID. IDs are never reused (STU-2).
ALTER TABLE institute
    ADD COLUMN last_student_no INT NOT NULL DEFAULT 0;

CREATE TABLE student (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id  BIGINT       NOT NULL,
    student_no    VARCHAR(30)  NOT NULL,
    full_name     VARCHAR(150) NOT NULL,
    date_of_birth DATE         NOT NULL,
    gender        VARCHAR(20)  NULL,
    school        VARCHAR(150) NOT NULL,
    grade         INT          NOT NULL,
    address       VARCHAR(300) NOT NULL,
    mobile        VARCHAR(16)  NULL,
    consent_by    VARCHAR(150) NOT NULL,
    consent_at    DATETIME(6)  NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_student_no UNIQUE (institute_id, student_no),
    CONSTRAINT uq_student_tenant UNIQUE (institute_id, id),
    INDEX ix_student_name (institute_id, full_name, date_of_birth),
    INDEX ix_student_grade (institute_id, status, grade),
    CONSTRAINT fk_student_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE parent (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id BIGINT       NOT NULL,
    full_name    VARCHAR(150) NOT NULL,
    mobile       VARCHAR(16)  NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_parent_mobile UNIQUE (institute_id, mobile),
    CONSTRAINT uq_parent_tenant UNIQUE (institute_id, id),
    CONSTRAINT fk_parent_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE student_parent (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    student_id   BIGINT      NOT NULL,
    parent_id    BIGINT      NOT NULL,
    relationship VARCHAR(20) NOT NULL,
    is_primary   BOOLEAN     NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_student_parent UNIQUE (institute_id, student_id, parent_id),
    CONSTRAINT fk_student_parent_student FOREIGN KEY (institute_id, student_id)
        REFERENCES student (institute_id, id),
    CONSTRAINT fk_student_parent_parent FOREIGN KEY (institute_id, parent_id)
        REFERENCES parent (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
