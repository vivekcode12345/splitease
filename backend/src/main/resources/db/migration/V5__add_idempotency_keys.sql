CREATE TABLE idempotency_keys (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    endpoint VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_status INT NULL,
    response_body JSON NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_idempotency_user_key_endpoint
        UNIQUE (user_id, idempotency_key, endpoint),
    CONSTRAINT fk_idempotency_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);
