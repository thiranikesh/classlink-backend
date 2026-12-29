-- Monthly fees, payments and waivers (FEE-1 to FEE-15). The balance and status are calculated, so they are not stored.

-- Receipt numbers have no gaps, because a payment that fails does not use one.
ALTER TABLE institute ADD COLUMN last_receipt_no INT NOT NULL DEFAULT 0;

-- fee_month is the first day of the month. An amount of 0 means that nothing is charged for that month.
CREATE TABLE fee_record (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    institute_id BIGINT         NOT NULL,
    enrolment_id BIGINT         NOT NULL,
    fee_month    DATE           NOT NULL,
    amount       DECIMAL(10, 2) NOT NULL,
    due_date     DATE           NOT NULL,
    created_at   DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_fee_record_month UNIQUE (institute_id, enrolment_id, fee_month),
    CONSTRAINT uq_fee_record_tenant UNIQUE (institute_id, id),
    INDEX ix_fee_record_month (institute_id, fee_month),
    CONSTRAINT fk_fee_record_enrolment FOREIGN KEY (institute_id, enrolment_id) REFERENCES enrolment (institute_id, id),
    CONSTRAINT ck_fee_record_amount CHECK (amount >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Never edited or deleted, only voided. The key stops a repeated request from paying twice.
CREATE TABLE payment (
    id              BIGINT         NOT NULL AUTO_INCREMENT,
    institute_id    BIGINT         NOT NULL,
    student_id      BIGINT         NOT NULL,
    receipt_no      INT            NOT NULL,
    amount          DECIMAL(10, 2) NOT NULL,
    method          VARCHAR(20)    NOT NULL,
    reference       VARCHAR(100)   NULL,
    received_by     BIGINT         NOT NULL,
    idempotency_key VARCHAR(36)    NOT NULL,
    voided_at       DATETIME(6)    NULL,
    voided_by       BIGINT         NULL,
    void_reason     VARCHAR(300)   NULL,
    created_at      DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_payment_receipt UNIQUE (institute_id, receipt_no),
    CONSTRAINT uq_payment_key UNIQUE (institute_id, idempotency_key),
    CONSTRAINT uq_payment_tenant UNIQUE (institute_id, id),
    INDEX ix_payment_student (institute_id, student_id),
    CONSTRAINT fk_payment_student FOREIGN KEY (institute_id, student_id) REFERENCES student (institute_id, id),
    CONSTRAINT fk_payment_receiver FOREIGN KEY (institute_id, received_by) REFERENCES user_account (institute_id, id),
    CONSTRAINT fk_payment_voider FOREIGN KEY (institute_id, voided_by) REFERENCES user_account (institute_id, id),
    CONSTRAINT ck_payment_amount CHECK (amount > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE payment_item (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    institute_id  BIGINT         NOT NULL,
    payment_id    BIGINT         NOT NULL,
    fee_record_id BIGINT         NOT NULL,
    amount        DECIMAL(10, 2) NOT NULL,
    created_at    DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_payment_item UNIQUE (institute_id, payment_id, fee_record_id),
    INDEX ix_payment_item_fee (institute_id, fee_record_id),
    CONSTRAINT fk_payment_item_payment FOREIGN KEY (institute_id, payment_id) REFERENCES payment (institute_id, id),
    CONSTRAINT fk_payment_item_fee FOREIGN KEY (institute_id, fee_record_id) REFERENCES fee_record (institute_id, id),
    CONSTRAINT ck_payment_item_amount CHECK (amount > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE fee_waiver (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    institute_id  BIGINT         NOT NULL,
    fee_record_id BIGINT         NOT NULL,
    amount        DECIMAL(10, 2) NOT NULL,
    reason        VARCHAR(300)   NOT NULL,
    waived_by     BIGINT         NOT NULL,
    created_at    DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    INDEX ix_fee_waiver_fee (institute_id, fee_record_id),
    CONSTRAINT fk_fee_waiver_fee FOREIGN KEY (institute_id, fee_record_id) REFERENCES fee_record (institute_id, id),
    CONSTRAINT fk_fee_waiver_user FOREIGN KEY (institute_id, waived_by) REFERENCES user_account (institute_id, id),
    CONSTRAINT ck_fee_waiver_amount CHECK (amount > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
