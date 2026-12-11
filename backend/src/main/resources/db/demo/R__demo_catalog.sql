INSERT INTO categories(id,name) VALUES (1, 'Women'),
(2, 'Men'),
(3, 'Kids'),
(4, 'Beauty'),
(5, 'Home & Living');
INSERT INTO brands(id,name) VALUES (1, 'Form Studio'),
(2, 'Aster & Loom'),
(3, 'Northline'),
(4, 'Field Notes');
INSERT INTO products(id,category_id,brand_id,name,description,specifications,product_type,original_price,price) VALUES
(1, 1, 1, 'The Weekend Shirt', 'A considered shirt for the everyday wardrobe.', 'See care label before washing.', 'Shirt', 2499, 1599),
(2, 1, 2, 'After Hours Midi', 'A considered dress for the everyday wardrobe.', 'See care label before washing.', 'Dress', 4999, 3299),
(3, 2, 3, 'Everyday Oxford', 'A considered shirt for the everyday wardrobe.', 'See care label before washing.', 'Shirt', 2399, 1699),
(4, 2, 3, 'Straight Fit Denim', 'A considered jeans for the everyday wardrobe.', 'See care label before washing.', 'Jeans', 3199, 2299),
(5, 1, 1, 'Metro Carryall', 'A considered handbag for the everyday wardrobe.', 'See care label before washing.', 'Handbag', 3999, 2799),
(6, 2, 4, 'Court Classic', 'A considered sneakers for the everyday wardrobe.', 'See care label before washing.', 'Sneakers', 4599, 3199),
(7, 3, 4, 'Play Day Layers', 'A considered t-shirt for the everyday wardrobe.', 'See care label before washing.', 'T-shirt', 1599, 999),
(8, 4, 2, 'Daily Ritual Set', 'A considered skincare for the everyday wardrobe.', 'For external use. Follow directions on packaging.', 'Skincare', 2199, 1499),
(9, 5, 1, 'Sunday Ceramic Set', 'A considered ceramics for the everyday wardrobe.', 'Glazed finish. Hand wash.', 'Ceramics', 2999, 2199),
(10, 2, 4, 'Ribbed Crew Socks', 'A considered socks for the everyday wardrobe.', 'See care label before washing.', 'Socks', 699, 499);
INSERT INTO product_images(product_id,url,position) VALUES
(1, '/editorial/weekend-shirt.jpg', 0),
(2, '/editorial/after-hours-midi.jpg', 0),
(3, '/editorial/everyday-oxford.jpg', 0),
(4, '/editorial/straight-denim.jpg', 0),
(5, '/editorial/metro-carryall.jpg', 0),
(6, '/editorial/court-classic.jpg', 0),
(7, '/editorial/play-day.jpg', 0),
(8, '/editorial/daily-ritual.jpg', 0),
(9, '/editorial/sunday-ceramics.jpg', 0),
(10, '/editorial/ribbed-socks.jpg', 0);
INSERT INTO product_variants(product_id,sku,size,color,stock) VALUES
(1, 'SQ-1-1', 'XS', 'Ivory', 18),
(1, 'SQ-1-2', 'S', 'Ivory', 18),
(1, 'SQ-1-3', 'M', 'Ivory', 18),
(1, 'SQ-1-4', 'L', 'Ivory', 18),
(2, 'SQ-2-1', 'XS', 'Black', 18),
(2, 'SQ-2-2', 'S', 'Black', 18),
(2, 'SQ-2-3', 'M', 'Black', 18),
(2, 'SQ-2-4', 'L', 'Black', 18),
(3, 'SQ-3-1', 'S', 'Blue', 18),
(3, 'SQ-3-2', 'M', 'Blue', 18),
(3, 'SQ-3-3', 'L', 'Blue', 18),
(3, 'SQ-3-4', 'XL', 'Blue', 18),
(4, 'SQ-4-1', '30', 'Indigo', 18),
(4, 'SQ-4-2', '32', 'Indigo', 18),
(4, 'SQ-4-3', '34', 'Indigo', 18),
(4, 'SQ-4-4', '36', 'Indigo', 18),
(5, 'SQ-5-1', 'One size', 'Tan', 18),
(6, 'SQ-6-1', '7', 'White', 18),
(6, 'SQ-6-2', '8', 'White', 18),
(6, 'SQ-6-3', '9', 'White', 18),
(6, 'SQ-6-4', '10', 'White', 18),
(7, 'SQ-7-1', '4Y', 'Cream', 18),
(7, 'SQ-7-2', '6Y', 'Cream', 18),
(7, 'SQ-7-3', '8Y', 'Cream', 18),
(8, 'SQ-8-1', 'One size', 'Clear', 18),
(9, 'SQ-9-1', 'One size', 'Sand', 18),
(10, 'SQ-10-1', 'One size', 'White', 18);
INSERT INTO coupons(code,kind,amount,minimum,maximum,expires_at,usage_limit,advertised) VALUES
('FIRSTLOOK','PERCENT',10,999,500,'2035-01-01 00:00:00',10000,TRUE);
INSERT INTO product_recommendations VALUES (3,4,20),(4,3,20),(6,10,20),(2,5,20),(7,6,20);



