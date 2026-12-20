-- CHỈ DÙNG KHI PHÁT TRIỂN / KIỂM THỬ bộ dữ liệu docs/du-lieu-tu-van. Không đặt vào db/migration.
-- Giá là giá tham khảo theo khảo sát thị trường Facebook (12–18/12/2026), không phải bảng giá chính thức của công ty.
-- Chạy SAU seed-dev.sql (giữ NPK 16-16-8, Ure 46, Kali clorua).
INSERT INTO product(name, unit, price_vnd, stock_qty) VALUES
 ('Hữu cơ bột Nhật 50-60% OM',      'bao 15kg', 66000,  400),
 ('Phân gà ủ vi sinh',              'bao 25kg', 55000,  600),
 ('Hữu cơ viên nở Hàn Quốc 85% OM', 'bao 20kg', 140000, 250),
 ('Hữu cơ vi sinh bột HP',          'bao 25kg', 135000, 0);
