-- V002: Chỉ mục tra cứu và ràng buộc toàn vẹn (E.4)

CREATE UNIQUE INDEX uq_menu_items_lower_name ON menu_items (LOWER(name));

CREATE INDEX idx_reservations_table_time
    ON reservations (table_id, start_time, end_time)
    WHERE status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN');

CREATE INDEX idx_reservations_code_phone ON reservations (code, phone);
CREATE INDEX idx_reservations_start_time ON reservations (start_time);
CREATE INDEX idx_reservation_histories_res ON reservation_histories (reservation_id, changed_at);

CREATE UNIQUE INDEX uq_orders_active_table
    ON orders (table_id)
    WHERE status IN ('OPEN', 'INVOICED');

CREATE INDEX idx_orders_reservation ON orders (reservation_id);
CREATE INDEX idx_order_items_order ON order_items (order_id);

CREATE INDEX idx_invoices_paid_at
    ON invoices (paid_at)
    WHERE status = 'PAID';

CREATE INDEX idx_invoices_created_at ON invoices (created_at);
CREATE INDEX idx_user_sessions_user ON user_sessions (user_id);
