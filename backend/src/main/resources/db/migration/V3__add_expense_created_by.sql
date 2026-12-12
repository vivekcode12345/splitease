ALTER TABLE expenses
    ADD COLUMN created_by BIGINT NULL AFTER paid_by;

UPDATE expenses
SET created_by = paid_by
WHERE created_by IS NULL;

ALTER TABLE expenses
    MODIFY COLUMN created_by BIGINT NOT NULL;

ALTER TABLE expenses
    ADD CONSTRAINT fk_expenses_created_by
        FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE RESTRICT;
