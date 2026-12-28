-- Halls, classes, weekly timetable, class dates and enrolments (CLS-1 to CLS-8).
-- Composite foreign keys stop links between two institutes (TEN-7).

CREATE TABLE hall (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id BIGINT       NOT NULL,
    name         VARCHAR(100) NOT NULL,
    capacity     INT          NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_hall_name UNIQUE (institute_id, name),
    CONSTRAINT uq_hall_tenant UNIQUE (institute_id, id),
    CONSTRAINT fk_hall_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- The teacher is a staff account with the teacher role.
CREATE TABLE class (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    institute_id BIGINT         NOT NULL,
    name         VARCHAR(150)   NOT NULL,
    subject      VARCHAR(100)   NOT NULL,
    grade        INT            NOT NULL,
    medium       VARCHAR(20)    NOT NULL,
    teacher_id   BIGINT         NOT NULL,
    monthly_fee  DECIMAL(10, 2) NOT NULL,
    capacity     INT            NOT NULL,
    start_date   DATE           NOT NULL,
    status       VARCHAR(20)    NOT NULL,
    created_at   DATETIME(6)    NOT NULL,
    updated_at   DATETIME(6)    NOT NULL,
    version      BIGINT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_class_tenant UNIQUE (institute_id, id),
    INDEX ix_class_list (institute_id, status, grade),
    CONSTRAINT fk_class_institute FOREIGN KEY (institute_id) REFERENCES institute (id),
    CONSTRAINT fk_class_teacher FOREIGN KEY (institute_id, teacher_id) REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- day_of_week is 1 for Monday to 7 for Sunday. valid_to is the last day, or null when no end is planned.
CREATE TABLE timetable_slot (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    class_id     BIGINT      NOT NULL,
    hall_id      BIGINT      NOT NULL,
    day_of_week  INT         NOT NULL,
    start_time   TIME        NOT NULL,
    end_time     TIME        NOT NULL,
    valid_from   DATE        NOT NULL,
    valid_to     DATE        NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_timetable_slot_tenant UNIQUE (institute_id, id),
    INDEX ix_timetable_slot_day (institute_id, day_of_week),
    CONSTRAINT fk_timetable_slot_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT fk_timetable_slot_hall FOREIGN KEY (institute_id, hall_id) REFERENCES hall (institute_id, id),
    CONSTRAINT ck_timetable_slot_time CHECK (end_time > start_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- starts_at and ends_at are local times in Sri Lanka. planned_date is the date from the timetable. It stays the
-- same when a class is moved, so the daily job does not create the original date again.
CREATE TABLE class_session (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id  BIGINT       NOT NULL,
    class_id      BIGINT       NOT NULL,
    slot_id       BIGINT       NOT NULL,
    hall_id       BIGINT       NOT NULL,
    planned_date  DATE         NOT NULL,
    starts_at     DATETIME     NOT NULL,
    ends_at       DATETIME     NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    change_reason VARCHAR(300) NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_class_session_date UNIQUE (institute_id, slot_id, planned_date),
    CONSTRAINT uq_class_session_tenant UNIQUE (institute_id, id),
    INDEX ix_class_session_time (institute_id, starts_at),
    INDEX ix_class_session_class (institute_id, class_id, starts_at),
    CONSTRAINT fk_class_session_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT fk_class_session_slot FOREIGN KEY (institute_id, slot_id) REFERENCES timetable_slot (institute_id, id),
    CONSTRAINT fk_class_session_hall FOREIGN KEY (institute_id, hall_id) REFERENCES hall (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- end_date is the day the student left: from that day on they are not enrolled and their seat is free.
CREATE TABLE enrolment (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    student_id   BIGINT      NOT NULL,
    class_id     BIGINT      NOT NULL,
    start_date   DATE        NOT NULL,
    end_date     DATE        NULL,
    created_at   DATETIME(6) NOT NULL,
    updated_at   DATETIME(6) NOT NULL,
    version      BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_enrolment_tenant UNIQUE (institute_id, id),
    INDEX ix_enrolment_class (institute_id, class_id, end_date),
    INDEX ix_enrolment_student (institute_id, student_id, end_date),
    CONSTRAINT fk_enrolment_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id),
    CONSTRAINT fk_enrolment_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT ck_enrolment_dates CHECK (end_date IS NULL OR end_date >= start_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
