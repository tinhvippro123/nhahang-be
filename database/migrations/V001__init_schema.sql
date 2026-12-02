-- V001: Khởi tạo schema PostgreSQL cho hệ thống quản lý nhà hàng và đặt bàn trực tuyến (E.2 / E.4)

CREATE TABLE roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(30) NOT NULL UNIQUE
);

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES roles(id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE user_sessions (
    id VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at TIMESTAMPTZ
);

CREATE TABLE dining_tables (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(10) NOT NULL UNIQUE,
    area VARCHAR(50) NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity BETWEEN 1 AND 20),
    status VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    note VARCHAR(200) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE menu_items (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    category VARCHAR(50) NOT NULL,
    price NUMERIC(12, 0) NOT NULL CHECK (price BETWEEN 1000 AND 10000000),
    icon VARCHAR(16) NOT NULL DEFAULT '🍽️',
    description VARCHAR(300) NOT NULL DEFAULT '',
    status VARCHAR(20) NOT NULL CHECK (status IN ('AVAILABLE', 'UNAVAILABLE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE reservations (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(16) NOT NULL UNIQUE,
    table_id BIGINT NOT NULL REFERENCES dining_tables(id),
    party_size INTEGER NOT NULL CHECK (party_size BETWEEN 1 AND 20),
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    customer_name VARCHAR(60) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    email VARCHAR(120) NOT NULL DEFAULT '',
    note VARCHAR(200) NOT NULL DEFAULT '',
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    source VARCHAR(20) NOT NULL CHECK (source IN ('ONLINE', 'PHONE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_res_time CHECK (end_time > start_time)
);

CREATE TABLE reservation_histories (
    id BIGSERIAL PRIMARY KEY,
    reservation_id BIGINT NOT NULL REFERENCES reservations(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actor VARCHAR(80) NOT NULL,
    note VARCHAR(200) NOT NULL DEFAULT ''
);

CREATE TABLE orders (
    id BIGSERIAL PRIMARY KEY,
    table_id BIGINT NOT NULL REFERENCES dining_tables(id),
    reservation_id BIGINT REFERENCES reservations(id),
    guests INTEGER NOT NULL CHECK (guests BETWEEN 1 AND 20),
    status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'INVOICED', 'PAID', 'CANCELLED')),
    opened_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(80) NOT NULL
);

CREATE TABLE order_items (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    menu_item_id BIGINT NOT NULL REFERENCES menu_items(id),
    item_name VARCHAR(80) NOT NULL,
    item_icon VARCHAR(16) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    unit_price_snapshot NUMERIC(12, 0) NOT NULL CHECK (unit_price_snapshot >= 1000)
);

CREATE TABLE invoices (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(20) NOT NULL UNIQUE,
    order_id BIGINT NOT NULL UNIQUE REFERENCES orders(id),
    table_id BIGINT NOT NULL REFERENCES dining_tables(id),
    subtotal NUMERIC(12, 0) NOT NULL CHECK (subtotal >= 0),
    vat_rate NUMERIC(5, 4) NOT NULL DEFAULT 0.0800,
    vat_amount NUMERIC(12, 0) NOT NULL CHECK (vat_amount >= 0),
    total NUMERIC(12, 0) NOT NULL CHECK (total >= 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('UNPAID', 'PAID')),
    payment_method VARCHAR(20) CHECK (payment_method IS NULL OR payment_method IN ('CASH', 'CARD', 'TRANSFER')),
    received_amount NUMERIC(12, 0) CHECK (received_amount IS NULL OR received_amount >= 0),
    change_amount NUMERIC(12, 0) CHECK (change_amount IS NULL OR change_amount >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    paid_at TIMESTAMPTZ,
    created_by VARCHAR(80) NOT NULL,
    paid_by VARCHAR(80),
    idempotency_key VARCHAR(100) UNIQUE
);

CREATE TABLE payment_logs (
    id BIGSERIAL PRIMARY KEY,
    invoice_id BIGINT NOT NULL UNIQUE REFERENCES invoices(id),
    amount NUMERIC(12, 0) NOT NULL CHECK (amount >= 0),
    method VARCHAR(20) NOT NULL CHECK (method IN ('CASH', 'CARD', 'TRANSFER')),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    paid_by VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(100)
);
