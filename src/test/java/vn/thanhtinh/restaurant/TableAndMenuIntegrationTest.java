package vn.thanhtinh.restaurant;

import org.junit.jupiter.api.Test;
import vn.thanhtinh.restaurant.config.BusinessRules;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử CRUD bàn, thực đơn và bảo vệ dữ liệu đang liên quan đặt bàn / đơn món (I.4).
 */
class TableAndMenuIntegrationTest extends TestBase {

    @Test
    void tableCrudValidationAndDeactivationGuards() throws Exception {
        String admin = loginAsAdmin();

        // Tạo bàn mới thành công
        ApiResult created = post("/api/tables", Map.of("code", "b20", "area", "Tầng 2", "capacity", 4, "note", "Mới"), admin);
        assertEquals(201, created.status());
        assertEquals("B20", created.json().get("code").asText());
        long tableId = created.json().get("id").asLong();

        // Trùng mã -> 409; sai định dạng / sức chứa -> 422
        assertEquals(409, post("/api/tables", Map.of("code", "B20", "area", "Tầng 2", "capacity", 4), admin).status());
        assertEquals(422, post("/api/tables", Map.of("code", "INVALID", "area", "Tầng 1", "capacity", 4), admin).status());
        assertEquals(422, post("/api/tables", Map.of("code", "B21", "area", "Tầng 1", "capacity", 0), admin).status());

        // Tạo đặt bàn 4 khách vào bàn B20 ngày mai -> không thể giảm sức chứa xuống 2 hoặc ngừng hoạt động
        String tomorrow = LocalDate.now(BusinessRules.ZONE).plusDays(1).toString();
        ApiResult avail = get("/api/tables/availability?date=" + tomorrow + "&time=18:00&partySize=4", null);
        String startTime = avail.json().get("startTime").asText();
        ApiResult res = post("/api/reservations", Map.of(
                "tableId", tableId,
                "startTime", startTime,
                "partySize", 4,
                "customerName", "Nguyễn An",
                "phone", "0909123456"
        ), null);
        assertEquals(201, res.status());

        assertEquals(409, patch("/api/tables/" + tableId, Map.of("code", "B20", "area", "Tầng 2", "capacity", 2), admin).status());
        assertEquals(409, patch("/api/tables/" + tableId + "/status", Map.of("status", "INACTIVE"), admin).status());

        // Ngừng hoạt động bàn không có đặt bàn sắp tới -> thành công
        Long b02Id = jdbcTemplate.queryForObject("SELECT id FROM dining_tables WHERE code = 'B02'", Long.class);
        ApiResult off = patch("/api/tables/" + b02Id + "/status", Map.of("status", "INACTIVE"), admin);
        assertEquals(200, off.status());
        assertEquals("INACTIVE", off.json().get("status").asText());
    }

    @Test
    void menuPublicAndAdminCrudValidation() throws Exception {
        // Khách xem thực đơn công khai không cần đăng nhập
        ApiResult pub = get("/api/menu-items/public", null);
        assertEquals(200, pub.status());
        assertEquals(24, pub.json().size());

        String admin = loginAsAdmin();
        ApiResult created = post("/api/menu-items", Map.of(
                "name", "Bún bò Huế đặc biệt",
                "category", "Món chính",
                "price", 95000,
                "icon", "🍜",
                "description", "Giò heo, chả cua"
        ), admin);
        assertEquals(201, created.status());
        long id = created.json().get("id").asLong();

        // Trùng tên không phân biệt hoa thường -> 409; giá < 1000 -> 422
        assertEquals(409, post("/api/menu-items", Map.of("name", "bún bò huế đặc biệt", "category", "Món chính", "price", 90000), admin).status());
        assertEquals(422, post("/api/menu-items", Map.of("name", "Món giá lỗi", "category", "Món chính", "price", 500), admin).status());

        ApiResult toggled = patch("/api/menu-items/" + id + "/status", Map.of("status", "UNAVAILABLE"), admin);
        assertEquals(200, toggled.status());
        assertEquals("UNAVAILABLE", toggled.json().get("status").asText());
    }
}
