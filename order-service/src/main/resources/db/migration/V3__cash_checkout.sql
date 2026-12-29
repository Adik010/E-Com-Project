-- Existing orders used the card path. No address or delivery charge was recorded for them.
ALTER TABLE orders ADD (
    payment_method VARCHAR(8) NOT NULL DEFAULT 'CARD',
    delivery_mode VARCHAR(8),
    wilaya VARCHAR(40),
    delivery_fee DECIMAL(19,2),
    delivery_address VARCHAR(200),
    delivery_phone VARCHAR(16)
);
