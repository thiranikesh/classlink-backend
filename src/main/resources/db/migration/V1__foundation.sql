-- Institutes, accounts, login tokens, SMS queue and audit log.
-- Institute-owned tables have UNIQUE (institute_id, id) so that later tables can use
-- composite foreign keys, which stop links between two institutes (TEN-7).

CREATE TABLE platform_admin (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    email           VARCHAR(190) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    token_version   INT          NOT NULL DEFAULT 0,
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_platform_admin_email UNIQUE (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE institute (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    code             VARCHAR(20)  NOT NULL,
    name             VARCHAR(150) NOT NULL,
    address          VARCHAR(300) NOT NULL,
    contact_phone    VARCHAR(16)  NOT NULL,
    logo_path        VARCHAR(255) NULL,
    receipt_footer   VARCHAR(300) NULL,
    status           VARCHAR(20)  NOT NULL,
    rejection_reason VARCHAR(300) NULL,
    sms_limit        INT          NOT NULL,
    ai_limit         INT          NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_institute_code UNIQUE (code),
    INDEX ix_institute_status (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE institute_setting (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    institute_id           BIGINT        NOT NULL,
    join_fee_rule          VARCHAR(20)   NOT NULL,
    due_day                INT           NOT NULL,
    late_after_min         INT           NOT NULL,
    absent_after_min       INT           NOT NULL,
    show_rank              BOOLEAN       NOT NULL,
    attendance_alert_rate  INT           NOT NULL,
    student_ai_daily_limit INT           NOT NULL,
    payment_sms_enabled    BOOLEAN       NOT NULL,
    created_at             DATETIME(6)   NOT NULL,
    updated_at             DATETIME(6)   NOT NULL,
    version                BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_institute_setting UNIQUE (institute_id),
    CONSTRAINT fk_institute_setting_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE grade_boundary (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id   BIGINT      NOT NULL,
    grade          VARCHAR(5)  NOT NULL,
    min_percentage INT         NOT NULL,
    created_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_grade_boundary UNIQUE (institute_id, grade),
    CONSTRAINT fk_grade_boundary_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE user_account (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id    BIGINT       NOT NULL,
    username        VARCHAR(190) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    password_hash   VARCHAR(255) NULL,
    role            VARCHAR(20)  NOT NULL,
    mobile          VARCHAR(16)  NULL,
    email           VARCHAR(190) NULL,
    language        VARCHAR(5)   NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    token_version   INT          NOT NULL DEFAULT 0,
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_user_account_username UNIQUE (institute_id, username),
    CONSTRAINT uq_user_account_tenant UNIQUE (institute_id, id),
    INDEX ix_user_account_role (institute_id, role, status),
    CONSTRAINT fk_user_account_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Not filtered by institute automatically: applicants do not have an institute yet.
CREATE TABLE one_time_code (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NULL,
    user_id      BIGINT      NULL,
    mobile       VARCHAR(16) NOT NULL,
    purpose      VARCHAR(20) NOT NULL,
    code_hash    VARCHAR(255) NOT NULL,
    attempts     INT         NOT NULL DEFAULT 0,
    expires_at   DATETIME(6) NOT NULL,
    used_at      DATETIME(6) NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX ix_one_time_code_mobile (mobile, purpose, created_at),
    INDEX ix_one_time_code_user (institute_id, user_id, purpose, created_at),
    CONSTRAINT fk_one_time_code_user FOREIGN KEY (institute_id, user_id)
        REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Not filtered by institute automatically: found by hash before the institute is known.
CREATE TABLE refresh_token (
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id      BIGINT      NULL,
    user_id           BIGINT      NULL,
    platform_admin_id BIGINT      NULL,
    login_group       CHAR(36)    NOT NULL,
    token_hash        CHAR(64)    NOT NULL,
    expires_at        DATETIME(6) NOT NULL,
    used_at           DATETIME(6) NULL,
    revoked_at        DATETIME(6) NULL,
    created_at        DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash),
    INDEX ix_refresh_token_group (login_group),
    INDEX ix_refresh_token_expiry (expires_at),
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (institute_id, user_id)
        REFERENCES user_account (institute_id, id),
    CONSTRAINT fk_refresh_token_admin FOREIGN KEY (platform_admin_id) REFERENCES platform_admin (id),
    CONSTRAINT ck_refresh_token_owner CHECK (
        (platform_admin_id IS NOT NULL AND user_id IS NULL AND institute_id IS NULL)
        OR (platform_admin_id IS NULL AND user_id IS NOT NULL AND institute_id IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Institute wording that replaces the default message text.
CREATE TABLE sms_template (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id BIGINT       NOT NULL,
    event_type   VARCHAR(40)  NOT NULL,
    language     VARCHAR(5)   NOT NULL,
    text         VARCHAR(600) NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_sms_template UNIQUE (institute_id, event_type, language),
    CONSTRAINT fk_sms_template_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE sms_message (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id    BIGINT       NOT NULL,
    event_key       VARCHAR(120) NOT NULL,
    event_type      VARCHAR(40)  NOT NULL,
    recipient       VARCHAR(16)  NOT NULL,
    user_id         BIGINT       NULL,
    text            VARCHAR(800) NULL,
    language        VARCHAR(5)   NOT NULL,
    parts           INT          NOT NULL,
    priority        INT          NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6)  NOT NULL,
    provider_ref    VARCHAR(100) NULL,
    failure_reason  VARCHAR(300) NULL,
    sent_at         DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_sms_message_event UNIQUE (institute_id, event_key, recipient),
    INDEX ix_sms_message_queue (status, priority, next_attempt_at),
    INDEX ix_sms_message_history (institute_id, created_at),
    CONSTRAINT fk_sms_message_institute FOREIGN KEY (institute_id) REFERENCES institute (id),
    CONSTRAINT fk_sms_message_user FOREIGN KEY (institute_id, user_id)
        REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- actor_id refers to user_account or platform_admin, depending on actor_role.
CREATE TABLE audit_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    institute_id BIGINT       NOT NULL,
    actor_id     BIGINT       NULL,
    actor_name   VARCHAR(150) NOT NULL,
    actor_role   VARCHAR(20)  NOT NULL,
    action       VARCHAR(50)  NOT NULL,
    record_type  VARCHAR(50)  NOT NULL,
    record_id    BIGINT       NULL,
    old_values   JSON         NULL,
    new_values   JSON         NULL,
    reason       VARCHAR(300) NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX ix_audit_log_date (institute_id, created_at),
    INDEX ix_audit_log_action (institute_id, action, created_at),
    INDEX ix_audit_log_record (institute_id, record_type, record_id),
    CONSTRAINT fk_audit_log_institute FOREIGN KEY (institute_id) REFERENCES institute (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
