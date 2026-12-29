-- Disposable loopback accounts only. Both use demo-local-only.
INSERT INTO `user` (name, username, email, password, role) VALUES
 ('Client démo','client','client@example.invalid','$2a$10$fIPRzBBTMz0nlUaO1N6UK.XqJAEEiS5J//nX/xrU0KdqVtqkp.uo2','ROLE_CUSTOMER'),
 ('Équipe démo','staff','staff@example.invalid','$2a$10$fIPRzBBTMz0nlUaO1N6UK.XqJAEEiS5J//nX/xrU0KdqVtqkp.uo2','ROLE_STORE');
