-- CHỈ DÙNG KHI PHÁT TRIỂN / KIỂM THỬ. Chạy SAU seed-dev.sql và seed-huu-co-dev.sql (cần migration V23).
-- Số liệu là GIÁ THAM KHẢO lấy từ các đoạn tư vấn phân bón trên Messenger (10–11/12/2026), đã bỏ tên cửa hàng.
-- Không phải bảng giá chính thức. Khi có số thật: sửa file này, không cần sửa code.
-- NULL = chưa có số liệu: bot sẽ nói thẳng là chưa có thay vì đoán.

-- 1. Bổ sung thông số cho 4 sản phẩm hữu cơ đã có.
UPDATE product SET form = 'bột', organic_pct = 50, kg_per_unit = 15, origin = 'nhập khẩu Nhật Bản',
       suitable_crops = 'sầu riêng, cà phê, hồ tiêu, cây ăn trái',
       note = 'ủ lên men khử mùi, bột tơi mịn dễ rải; có bao jumbo 900kg'
 WHERE name = 'Hữu cơ bột Nhật 50-60% OM';
UPDATE product SET form = 'bột', organic_pct = 25, moisture_pct = 25, ph = 5.5, kg_per_unit = 25,
       origin = 'phân gà ủ tro trấu', suitable_crops = 'cà phê, sầu riêng, hồ tiêu, rau màu',
       note = 'đã ủ hoai'
 WHERE name = 'Phân gà ủ vi sinh';
UPDATE product SET form = 'viên nở', organic_pct = 85, kg_per_unit = 20, origin = 'Hàn Quốc',
       suitable_crops = 'sầu riêng, cây ăn trái, rau màu'
 WHERE name = 'Hữu cơ viên nở Hàn Quốc 85% OM';
UPDATE product SET form = 'bột', kg_per_unit = 25 WHERE name = 'Hữu cơ vi sinh bột HP';

-- 2. Các dòng phân gà theo đoạn tư vấn mẫu (giá theo tấn, giao tận vườn trong vùng không phụ thu).
INSERT INTO product (name, unit, price_vnd, stock_qty, form, organic_pct, moisture_pct, ph, origin,
                     kg_per_unit, price_per_ton_vnd, suitable_crops, note) VALUES
 ('Phân gà sấy HT',            'bao 25kg', 110000, 800, 'bột', NULL, NULL, NULL, 'phân gà sấy',
  25, 4400000, 'cà phê, sầu riêng, hồ tiêu', NULL),
 ('Phân gà nguyên chất bột',   'bao 25kg', 105000, 600, 'bột', 60, 20, NULL, '100% phân gà, không trộn tro trấu',
  25, 4200000, 'cà phê, sầu riêng, hồ tiêu, cây ăn trái', 'khô, không vón cục'),
 ('Phân gà nguyên chất viên',  'bao 25kg', 165000, 400, 'viên', 60, 20, NULL, '100% phân gà ép viên, không tro trấu',
  25, 6600000, 'cà phê, sầu riêng, hồ tiêu, cây ăn trái', 'tan vừa, đỡ công bón, ít trôi khi mưa trên đất dốc');

-- 3. Vùng giao hàng. Từ khóa gồm cả tên tỉnh cũ và mới vì khách vẫn gõ tên cũ.
INSERT INTO delivery_zone (name, keywords, surcharge_vnd_per_ton, lead_days_min, lead_days_max, min_order_ton, note) VALUES
 ('Đồng Nai', 'đồng nai, cẩm mỹ, long giao, long khánh, xuân lộc, thống nhất, trảng bom, định quán, tân phú, biên hòa, bình phước, đồng xoài, bù đăng',
  0, 2, 3, 1, NULL),
 ('Đông Nam Bộ', 'tây ninh, bình dương, tp hcm, hồ chí minh, sài gòn, bà rịa, vũng tàu, châu đức, xuyên mộc',
  0, 2, 4, 1, NULL),
 ('Miền Tây', 'miền tây, long an, tiền giang, bến tre, đồng tháp, vĩnh long, trà vinh, cần thơ, hậu giang, sóc trăng, an giang, kiên giang, bạc liêu, cà mau',
  0, 3, 5, 1, NULL),
 ('Đắk Lắk', 'đắk lắk, đăk lăk, dak lak, đak lak, buôn ma thuột, bmt, krông pắc, cư mgar, ea h''leo',
  100000, NULL, NULL, 1, 'giao lâu hơn miền Nam vì cần ghép xe'),
 ('Tây Nguyên khác', 'tây nguyên, đắk nông, đăk nông, gia nghĩa, lâm đồng, bảo lộc, di linh, đà lạt, gia lai, pleiku, kon tum',
  NULL, NULL, NULL, 1, 'cần ghép xe, nhân viên báo phí và ngày giao');
