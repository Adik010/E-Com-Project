-- The store SKU remains unique. Several configurations may share a reference.
ALTER TABLE product_variant ADD COLUMN (
    manufacturer_reference VARCHAR(100) NULL,
    color VARCHAR(50) NULL
);
