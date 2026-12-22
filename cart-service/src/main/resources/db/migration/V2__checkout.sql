ALTER TABLE cart ADD version BIGINT NOT NULL DEFAULT 0, ADD INDEX idx_owner(user_id);
ALTER TABLE cart_items ADD CONSTRAINT positive_units CHECK(quantity>0);
