ALTER TABLE product_variant ADD version BIGINT NOT NULL DEFAULT 0,
 ADD CONSTRAINT positive_stock CHECK (quantity>=0 AND price>0),
 ADD INDEX idx_available(brand_id,active);
CREATE TABLE stock_hold(order_id BIGINT PRIMARY KEY, state VARCHAR(255) NOT NULL);
CREATE TABLE hold_line(order_id BIGINT, variant_id BIGINT, units INT NOT NULL CHECK(units>0),
 PRIMARY KEY(order_id,variant_id), FOREIGN KEY(order_id) REFERENCES stock_hold(order_id),
 FOREIGN KEY(variant_id) REFERENCES product_variant(id));
CREATE TABLE price_history(id BIGINT AUTO_INCREMENT PRIMARY KEY, variant_id BIGINT NOT NULL,
 previous_price DECIMAL(19,2),price DECIMAL(19,2),changed_at TIMESTAMP(6),INDEX idx_history(variant_id,changed_at));
