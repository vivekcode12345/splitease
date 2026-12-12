ALTER TABLE expenses
    ADD COLUMN updated_by BIGINT NULL AFTER created_by;

ALTER TABLE expenses
    ADD CONSTRAINT fk_expenses_updated_by
        FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;
