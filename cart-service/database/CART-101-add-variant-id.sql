-- Manual migration: apply once to backed-up cart_db, with writers stopped.
-- Verify cart_items and cart_id exist; inspect existing data first.
-- Legacy items remain nullable; do not infer SKU from product/brand.
ALTER TABLE cart_items ADD COLUMN variant_id BIGINT NULL;
ALTER TABLE cart_items ADD CONSTRAINT uk_cart_variant UNIQUE (cart_id, variant_id);
-- Verify with SHOW CREATE TABLE cart_items;
