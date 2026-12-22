-- Manual migration: apply once to backed-up order_db, with writers stopped.
-- Existing historical order items retain NULL variant_id.
ALTER TABLE order_items ADD COLUMN variant_id BIGINT NULL;
-- Verify with SHOW CREATE TABLE order_items;
