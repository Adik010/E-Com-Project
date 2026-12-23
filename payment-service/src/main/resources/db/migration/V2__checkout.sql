CREATE TABLE payment_notice(order_id BIGINT PRIMARY KEY, email VARCHAR(255) NOT NULL,
 status VARCHAR(255) NOT NULL, sent BOOLEAN NOT NULL, INDEX pending(sent,order_id));
