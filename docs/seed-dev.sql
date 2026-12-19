-- CHỈ DÙNG KHI PHÁT TRIỂN: dữ liệu giả để thử AI-03. Không đặt vào db/migration.
INSERT INTO product(name, unit, price_vnd, stock_qty) VALUES
 ('NPK 16-16-8', 'bao', 420000, 35), ('Ure 46', 'bao', 390000, 120), ('Kali clorua', 'bao', 450000, 0);
INSERT INTO customer(display_name, debt_vnd) VALUES ('Khách mẫu A', 2500000), ('Khách mẫu B', 0);
INSERT INTO sales_order(customer_id, status, total_vnd) VALUES (1, 'DANG_GIAO', 4200000), (1, 'DA_GIAO', 1170000);
