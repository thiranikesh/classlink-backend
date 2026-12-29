-- One row for each AI request that was answered or is running. Counted against institute.ai_limit each month.
CREATE TABLE ai_usage (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    institute_id BIGINT      NOT NULL,
    user_id      BIGINT      NOT NULL,
    feature      VARCHAR(30) NOT NULL,
    tokens_in    INT         NOT NULL DEFAULT 0,
    tokens_out   INT         NOT NULL DEFAULT 0,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_ai_usage_tenant UNIQUE (institute_id, id),
    INDEX ix_ai_usage_month (institute_id, created_at),
    CONSTRAINT fk_ai_usage_user FOREIGN KEY (institute_id, user_id) REFERENCES user_account (institute_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
