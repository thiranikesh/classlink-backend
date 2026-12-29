-- Class materials (CLS-11). Each one is a file or a link, never both.
CREATE TABLE material (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    institute_id BIGINT        NOT NULL,
    class_id     BIGINT        NOT NULL,
    title        VARCHAR(150)  NOT NULL,
    topic        VARCHAR(100)  NULL,
    description  VARCHAR(1000) NULL,
    type         VARCHAR(20)   NOT NULL,
    file_path    VARCHAR(255)  NULL,
    file_name    VARCHAR(150)  NULL,
    file_size    BIGINT        NULL,
    link         VARCHAR(1000) NULL,
    created_at   DATETIME(6)   NOT NULL,
    updated_at   DATETIME(6)   NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_material_tenant UNIQUE (institute_id, id),
    INDEX ix_material_class (institute_id, class_id, created_at),
    CONSTRAINT fk_material_class FOREIGN KEY (institute_id, class_id) REFERENCES class (institute_id, id),
    CONSTRAINT ck_material_source CHECK ((file_path IS NULL) <> (link IS NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
