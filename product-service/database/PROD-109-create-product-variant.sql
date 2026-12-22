-- Apply manually to a backed-up product_db before deploying the new entity.
-- Requires MySQL 8.0.16+ for enforced CHECK constraints.
-- Verify brand.id is signed INT and brand uses InnoDB before execution.
-- Do not run against a schema where product_variant already exists.
CREATE TABLE product_variant (
    id BIGINT NOT NULL AUTO_INCREMENT,
    sku VARCHAR(100) NOT NULL,
    processor VARCHAR(100),
    ram VARCHAR(50),
    storage VARCHAR(100),
    price DECIMAL(12,2) NOT NULL,
    quantity INT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    brand_id INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_product_variant_sku UNIQUE (sku),
    CONSTRAINT ck_variant_sku CHECK (CHAR_LENGTH(TRIM(sku)) > 0),
    CONSTRAINT ck_variant_price CHECK (price > 0),
    CONSTRAINT ck_variant_quantity CHECK (quantity >= 0),
    CONSTRAINT fk_variant_brand FOREIGN KEY (brand_id) REFERENCES brand(id),
    INDEX idx_variant_brand (brand_id)
) ENGINE=InnoDB;
-- Existing size, brand price and images remain unchanged.
-- No automatic backfill: legacy sizes do not identify electronics configurations.
