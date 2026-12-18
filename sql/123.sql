use product_db;

INSERT INTO category (name) VALUES
('Men'),
('Women'),
('Kids');

INSERT INTO sub_category (name, category_id) VALUES
('T-Shirts', 1),
('Jeans', 1),
('Shirts', 1),

('Dresses', 2),
('Tops', 2),
('Jeans', 2),

('T-Shirts', 3),
('Shorts', 3);


INSERT INTO products (name, sub_category_id) VALUES
('Round Neck T-Shirt', 1),
('Polo T-Shirt', 1),

('Slim Fit Jeans', 2),
('Regular Jeans', 2),

('Formal Shirt', 3),

('Maxi Dress', 4),
('Crop Top', 5),

('Kids Cartoon T-Shirt', 7),
('Kids Cotton Shorts', 8);


INSERT INTO brand (name, price, products_id) VALUES
('Nike', 999.99, 1),
('Puma', 899.99, 1),

('Levis', 2499.00, 3),
('Spykar', 1999.00, 4),

('Peter England', 1599.00, 5),

('Zara', 3499.00, 6),

('H&M', 1299.00, 7),

('Allen Solly', 799.00, 8),

('FirstCry', 699.00, 9);






INSERT INTO size (size, quantity, brand_id) VALUES
('S', '15', 1),
('M', '20', 1),
('L', '10', 1),

('M', '18', 2),
('L', '12', 2),

('30', '8', 3),
('32', '12', 3),
('34', '10', 3),

('30', '5', 4),
('32', '9', 4),

('M', '7', 5),
('L', '6', 5),

('S', '10', 6),
('M', '9', 6),

('S', '12', 7),
('M', '14', 7),

('XS', '20', 8),
('S', '15', 8),

('2-3 Years', '10', 9),
('4-5 Years', '8', 9);







INSERT INTO images (url, brand_id) VALUES
('https://example.com/images/nike_roundneck_1.jpg', 1),
('https://example.com/images/nike_roundneck_2.jpg', 1),

('https://example.com/images/puma_polo.jpg', 2),

('https://example.com/images/levis_jeans.jpg', 3),

('https://example.com/images/spykar_jeans.jpg', 4),

('https://example.com/images/peterengland_shirt.jpg', 5),

('https://example.com/images/zara_dress.jpg', 6),

('https://example.com/images/hm_top.jpg', 7),

('https://example.com/images/allensolly_kids_tshirt.jpg', 8),

('https://example.com/images/firstcry_shorts.jpg', 9);




select * from images;
 