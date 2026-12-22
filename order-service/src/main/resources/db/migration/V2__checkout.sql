ALTER TABLE orders ADD version BIGINT NOT NULL DEFAULT 0, ADD request_key VARCHAR(100),
 ADD snapshot VARCHAR(255) UNIQUE, ADD currency VARCHAR(255), ADD email VARCHAR(255),
 ADD created_at TIMESTAMP(6), ADD session_id VARCHAR(255),
 ADD UNIQUE KEY user_request(user_id,request_key), ADD INDEX pending(order_status,created_at);
