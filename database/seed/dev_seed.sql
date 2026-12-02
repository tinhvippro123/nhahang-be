-- DỮ LIỆU GIẢ (MOCK/DEV SEED) phục vụ phát triển & kiểm thử — KHÔNG dùng cho môi trường vận hành (E.5)
-- Tài khoản mẫu (BCrypt): admin / admin123, nhanvien / nhanvien123

INSERT INTO roles (name) VALUES ('ADMIN'), ('STAFF')
ON CONFLICT (name) DO NOTHING;

INSERT INTO users (username, password_hash, full_name, active) VALUES
    ('admin', '$2a$10$wKKFumHBcLhZokQoZKfcoO.fhJANcvhBx.7FCWWybc1pUUWqNUU7S', 'Lê Thanh Tính', TRUE),
    ('nhanvien', '$2a$10$QyNY1rri10Jkv2WejWmy5eenJGVgEz6BNoGbcVCJw/kIqO51S5qfm', 'Nguyễn Thu Hà', TRUE)
ON CONFLICT (username) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id FROM users u JOIN roles r ON (
    (u.username = 'admin' AND r.name = 'ADMIN') OR
    (u.username = 'nhanvien' AND r.name = 'STAFF')
)
ON CONFLICT DO NOTHING;

INSERT INTO dining_tables (code, area, capacity, status, note) VALUES
    ('B01', 'Tầng 1', 2, 'ACTIVE', 'Cạnh cửa sổ'),
    ('B02', 'Tầng 1', 2, 'ACTIVE', ''),
    ('B03', 'Tầng 1', 4, 'ACTIVE', ''),
    ('B04', 'Tầng 1', 4, 'ACTIVE', ''),
    ('B05', 'Tầng 1', 4, 'ACTIVE', ''),
    ('B06', 'Tầng 1', 6, 'ACTIVE', 'Bàn tròn'),
    ('B07', 'Tầng 2', 4, 'ACTIVE', ''),
    ('B08', 'Tầng 2', 4, 'ACTIVE', ''),
    ('B09', 'Tầng 2', 6, 'ACTIVE', ''),
    ('B10', 'Tầng 2', 6, 'ACTIVE', ''),
    ('B11', 'Tầng 2', 8, 'ACTIVE', 'Bàn dài'),
    ('S01', 'Sân vườn', 4, 'ACTIVE', ''),
    ('S02', 'Sân vườn', 4, 'ACTIVE', ''),
    ('S03', 'Sân vườn', 6, 'INACTIVE', 'Đang sửa mái che'),
    ('V01', 'Phòng VIP', 10, 'ACTIVE', 'Có máy chiếu'),
    ('V02', 'Phòng VIP', 12, 'ACTIVE', 'Có karaoke')
ON CONFLICT (code) DO NOTHING;

INSERT INTO menu_items (name, category, price, icon, image_url, description, status) VALUES
    ('Gỏi cuốn tôm thịt', 'Khai vị', 65000, '🥢', '/images/menu/goi-cuon.jpg', 'Bánh tráng cuốn tôm, thịt ba chỉ, bún, rau thơm, chấm tương đậu phộng.', 'AVAILABLE'),
    ('Chả giò rế', 'Khai vị', 75000, '🥟', '/images/menu/cha-gio.jpg', 'Chả giò rế giòn rụm nhân tôm thịt, ăn kèm rau sống.', 'AVAILABLE'),
    ('Gỏi ngó sen tôm thịt', 'Khai vị', 95000, '🥗', '/images/menu/goi-ngo-sen.jpg', 'Ngó sen giòn trộn tôm, thịt, rau răm và nước mắm chua ngọt.', 'AVAILABLE'),
    ('Súp cua trứng bắc thảo', 'Khai vị', 55000, '🍲', '/images/menu/sup-cua.jpg', 'Súp cua thanh ngọt, trứng bắc thảo, nấm tuyết.', 'AVAILABLE'),
    ('Phở bò đặc biệt', 'Món chính', 85000, '🍜', '/images/menu/pho-bo.jpg', 'Nước dùng hầm xương 12 tiếng, tái, nạm, gầu, bò viên.', 'AVAILABLE'),
    ('Bún chả Hà Nội', 'Món chính', 75000, '🍜', '/images/menu/bun-cha.jpg', 'Chả nướng than hoa, nước chấm chua ngọt, bún tươi.', 'AVAILABLE'),
    ('Cơm tấm sườn bì chả', 'Món chính', 70000, '🍚', '/images/menu/com-tam.jpg', 'Sườn nướng mật ong, bì, chả trứng, mỡ hành.', 'AVAILABLE'),
    ('Cá kho tộ', 'Món chính', 145000, '🐟', '/images/menu/ca-kho-to.jpg', 'Cá basa kho tộ đất, tiêu xanh, ăn kèm cơm trắng.', 'AVAILABLE'),
    ('Bò lúc lắc', 'Món chính', 165000, '🥩', '/images/menu/bo-luc-lac.jpg', 'Thăn bò Úc xào lửa lớn, khoai tây chiên, salad.', 'AVAILABLE'),
    ('Gà nướng lá chanh', 'Món chính', 185000, '🍗', '/images/menu/ga-nuong.jpg', 'Nửa con gà ta nướng lá chanh, muối ớt xanh.', 'AVAILABLE'),
    ('Lẩu Thái hải sản', 'Lẩu', 359000, '🍲', '/images/menu/lau-thai.jpg', 'Tôm, mực, nghêu, cá, nước lẩu chua cay. Dành cho 3–4 người.', 'AVAILABLE'),
    ('Lẩu mắm miền Tây', 'Lẩu', 329000, '🥘', '/images/menu/lau-mam.jpg', 'Mắm cá linh, cá lóc, tôm, thịt ba chỉ, rau đồng.', 'AVAILABLE'),
    ('Lẩu gà lá é', 'Lẩu', 299000, '🍲', '/images/menu/lau-ga-la-e.jpg', 'Gà ta, lá é Phú Yên, măng chua.', 'UNAVAILABLE'),
    ('Tôm sú nướng muối ớt', 'Hải sản', 245000, '🦐', '/images/menu/tom-su-nuong.jpg', '500g tôm sú nướng muối ớt thơm cay.', 'AVAILABLE'),
    ('Cua rang me', 'Hải sản', 395000, '🦀', '/images/menu/cua-rang-me.jpg', 'Cua thịt Cà Mau rang sốt me chua ngọt.', 'AVAILABLE'),
    ('Mực hấp gừng', 'Hải sản', 175000, '🦑', '/images/menu/muc-hap-gung.jpg', 'Mực ống tươi hấp gừng sả.', 'AVAILABLE'),
    ('Chè khúc bạch', 'Tráng miệng', 45000, '🍮', '/images/menu/che-khuc-bach.jpg', 'Khúc bạch hạnh nhân, nhãn, hạt é.', 'AVAILABLE'),
    ('Bánh flan caramel', 'Tráng miệng', 35000, '🍮', '/images/menu/banh-flan.jpg', 'Flan trứng sữa mềm mịn, caramel đắng nhẹ.', 'AVAILABLE'),
    ('Trái cây theo mùa', 'Tráng miệng', 65000, '🍉', '/images/menu/trai-cay.jpg', 'Đĩa trái cây tươi theo mùa.', 'AVAILABLE'),
    ('Trà sen', 'Đồ uống', 25000, '🍵', '/images/menu/tra-sen.jpg', 'Trà ướp sen Tây Hồ.', 'AVAILABLE'),
    ('Nước ép cam', 'Đồ uống', 45000, '🍊', '/images/menu/nuoc-ep-cam.jpg', 'Cam sành vắt tươi.', 'AVAILABLE'),
    ('Cà phê sữa đá', 'Đồ uống', 35000, '☕', '/images/menu/ca-phe-sua-da.jpg', 'Cà phê phin truyền thống.', 'AVAILABLE'),
    ('Bia Sài Gòn', 'Đồ uống', 30000, '🍺', '/images/menu/bia-sai-gon.jpg', 'Chai 330ml.', 'AVAILABLE'),
    ('Sinh tố bơ', 'Đồ uống', 50000, '🥑', '/images/menu/sinh-to-bo.jpg', 'Bơ sáp Đắk Lắk xay cùng sữa đặc.', 'AVAILABLE')
ON CONFLICT DO NOTHING;
