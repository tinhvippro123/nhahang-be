-- V003: Bổ sung cột image_url cho thực đơn món ăn (ảnh món thật)

ALTER TABLE menu_items
    ADD COLUMN image_url VARCHAR(500) NOT NULL DEFAULT '';
