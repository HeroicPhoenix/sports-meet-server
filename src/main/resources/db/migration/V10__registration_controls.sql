CREATE TABLE registration_policy (
 id INT NOT NULL PRIMARY KEY,
 enabled BOOLEAN NOT NULL DEFAULT TRUE,
 code_required BOOLEAN NOT NULL DEFAULT FALSE,
 version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO registration_policy(id) VALUES(1);
CREATE TABLE registration_code (
 code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL PRIMARY KEY,
 batch_id VARCHAR(36) NOT NULL,
 created_by VARCHAR(36) NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 used_by VARCHAR(36) NULL,
 used_at TIMESTAMP(6) NULL,
 KEY ix_registration_batch(batch_id),
 KEY ix_registration_created(created_at,code),
 CONSTRAINT fk_registration_creator FOREIGN KEY(created_by) REFERENCES app_user(id),
 CONSTRAINT fk_registration_user FOREIGN KEY(used_by) REFERENCES app_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
