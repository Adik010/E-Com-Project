-- Illustrative records only, for the empty H2 catalogue. No live stock or prices.
INSERT INTO category (id,name) VALUES (1,'Smartphones'),(2,'Informatique'),(3,'Audio'),(4,'Impression'),(5,'Électroménager');
INSERT INTO sub_category (id,name,category_id) VALUES
 (1,'Android',1),(2,'PC portables',2),(3,'Casques',3),(4,'Écrans',2),
 (5,'Imprimantes laser',4),(6,'Consommables',4),(7,'Souris',2),(8,'Réfrigérateurs',5);
INSERT INTO products (id,name,sub_category_id) VALUES
 (1,'Nova 70 SE',1),(2,'Latitude 7400',2),(3,'Casque sans fil H50',3),(4,'Écran B200S 24″',4),
 (5,'Imprimante laser L200',5),(6,'Toner TK130',6),(7,'Souris sans fil M20',7),(8,'Réfrigérateur 480 L',8);
INSERT INTO brand (id,name,price,products_id) VALUES
 (1,'Condor',18745,1),(2,'Dell',74900,2),(3,'Studio',8900,3),(4,'Dahua',27850,4),
 (5,'Office',31500,5),(6,'WiPrint',700,6),(7,'Studio',1850,7),(8,'Iris',79413.11,8);
INSERT INTO images (url,brand_id) VALUES ('/art/phone.svg',1),('/art/laptop.svg',2),('/art/headphones.svg',3),
 ('/art/monitor.svg',4),('/art/printer.svg',5),('/art/toner.svg',6),('/art/mouse.svg',7),('/art/fridge.svg',8);
INSERT INTO product_variant (id,version,sku,manufacturer_reference,color,processor,ram,storage,price,quantity,active,brand_id) VALUES
 (101,0,'WS-PH-662','SP662','Vert','Octa-core','8 Go','128 Go',18745,6,true,1),
 (102,0,'WS-PC-I5','L7400-I5','Argent','Intel Core i5','8 Go','256 Go SSD',74900,4,true,2),
 (103,0,'WS-AU-H50','H50','Ivoire',NULL,NULL,NULL,8900,8,true,3),
 (104,0,'WS-SC-24','B200S-24','Noir',NULL,NULL,NULL,27850,0,true,4),
 (105,0,'WS-PR-200','L200','Blanc',NULL,NULL,NULL,31500,2,true,5),
 (106,0,'WS-TK-130','WP-TON-TK130','Noir',NULL,NULL,NULL,700,15,true,6),
 (107,0,'WS-MS-M20','M20','Graphite',NULL,NULL,NULL,1850,1,true,7),
 (108,0,'WS-FR-480','IR-DD480SG','Gris',NULL,NULL,NULL,79413.11,3,true,8),
 (109,0,'WS-PC-I7','L7400-I7','Argent','Intel Core i7','16 Go','512 Go SSD',88165.79,2,true,2),
 (110,0,'WS-PH-667','SP667','Noir','Octa-core','8 Go','128 Go',21850,0,true,1);
