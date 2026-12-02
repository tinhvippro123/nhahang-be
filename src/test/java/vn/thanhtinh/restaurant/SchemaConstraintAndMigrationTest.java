package vn.thanhtinh.restaurant;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm tra migration SQL đã chạy và các ràng buộc CHECK / UNIQUE trong PostgreSQL hoạt động (E.4 / I.4).
 */
class SchemaConstraintAndMigrationTest extends TestBase {

    @Test
    void migrationsAppliedAndHealthIsUp() throws Exception {
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM schema_migrations ORDER BY version", String.class);
        assertTrue(versions.containsAll(List.of("V001", "V002")));

        ApiResult health = get("/api/health", null);
        assertEquals(200, health.status());
        assertEquals("UP", health.json().get("status").asText());
        assertEquals("UP", health.json().get("database").asText());
    }

    @Test
    void postgresCheckAndUniqueConstraintsRejectInvalidData() {
        // Sức chứa bàn ngoài [1..20]
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("INSERT INTO dining_tables (code, area, capacity, status) VALUES ('X01','Tầng 1',0,'ACTIVE')"));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("INSERT INTO dining_tables (code, area, capacity, status) VALUES ('X02','Tầng 1',21,'ACTIVE')"));
        // Trùng mã bàn
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("INSERT INTO dining_tables (code, area, capacity, status) VALUES ('B01','Tầng 1',4,'ACTIVE')"));

        // Giá món < 1000 và trùng tên món không phân biệt hoa/thường
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("INSERT INTO menu_items (name, category, price, status) VALUES ('Món lỗi','Khai vị',500,'AVAILABLE')"));
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("INSERT INTO menu_items (name, category, price, status) VALUES ('phở bò đặc biệt','Món chính',85000,'AVAILABLE')"));

        // Đặt bàn có end_time <= start_time
        Long tableId = jdbcTemplate.queryForObject("SELECT id FROM dining_tables WHERE code = 'B01'", Long.class);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("""
                        INSERT INTO reservations (code, table_id, party_size, start_time, end_time, customer_name, phone, status, source)
                        VALUES ('TTTEST01', ?, 2, NOW() + INTERVAL '2 hour', NOW() + INTERVAL '1 hour', 'Khach', '0909123456', 'PENDING', 'ONLINE')
                        """, tableId));

        // Dòng order có quantity = 0
        jdbcTemplate.update("INSERT INTO orders (table_id, guests, status, created_by) VALUES (?, 2, 'OPEN', 'Test')", tableId);
        Long orderId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM orders", Long.class);
        Long menuId = jdbcTemplate.queryForObject("SELECT id FROM menu_items LIMIT 1", Long.class);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("""
                        INSERT INTO order_items (order_id, menu_item_id, item_name, item_icon, quantity, unit_price_snapshot)
                        VALUES (?, ?, 'Mon', '🍜', 0, 50000)
                        """, orderId, menuId));
    }
}
