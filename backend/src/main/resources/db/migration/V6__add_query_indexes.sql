CREATE INDEX idx_expenses_group_created_at ON expenses(group_id, created_at);
CREATE INDEX idx_expenses_group_category ON expenses(group_id, category);
CREATE INDEX idx_settlements_group_settled_at ON settlements(group_id, settled_at);
