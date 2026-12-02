package vn.thanhtinh.restaurant;

import org.junit.jupiter.api.Test;
import vn.thanhtinh.restaurant.config.BusinessRules;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử báo cáo doanh thu và đặt bàn (L.1): chỉ tính hóa đơn PAID, lọc ngày hợp lệ.
 */
class ReportIntegrationTest extends TestBase {

    @Test
    void reportsCountOnlyPaidInvoicesAndValidateRange() throws Exception {
        String admin = loginAsAdmin();
        String staff = loginAsStaff();

        Long tableId = jdbcTemplate.queryForObject("SELECT id FROM dining_tables WHERE code = 'B04'", Long.class);
        Long menuId = jdbcTemplate.queryForObject("SELECT id FROM menu_items WHERE name = 'Gỏi cuốn tôm thịt'", Long.class);

        // Đơn 1: lập hóa đơn nhưng CHƯA thanh toán -> doanh thu vẫn phải = 0
        long order1 = post("/api/orders/walk-in", Map.of("tableId", tableId, "guests", 2), staff).json().get("id").asLong();
        post("/api/orders/" + order1 + "/items", Map.of("menuItemId", menuId, "quantity", 2), staff);
        long inv1 = post("/api/invoices/from-order/" + order1, null, staff).json().get("id").asLong();

        String today = LocalDate.now(BusinessRules.ZONE).toString();
        ApiResult dashUnpaid = get("/api/reports/dashboard", admin);
        assertEquals(200, dashUnpaid.status());
        assertEquals(0L, dashUnpaid.json().get("today").get("revenue").asLong());
        assertEquals(1L, dashUnpaid.json().get("today").get("unpaidInvoices").asLong());

        // Thanh toán hóa đơn -> doanh thu hôm nay phải đúng bằng tổng hóa đơn (130.000 + 8% VAT = 140.400)
        post("/api/invoices/" + inv1 + "/pay", Map.of("method", "CARD", "idempotencyKey", "rep-1"), staff);

        ApiResult dashPaid = get("/api/reports/dashboard", admin);
        assertEquals(140400L, dashPaid.json().get("today").get("revenue").asLong());
        assertEquals(1L, dashPaid.json().get("today").get("paidInvoices").asLong());

        ApiResult summary = get("/api/reports/summary?from=" + today + "&to=" + today, admin);
        assertEquals(200, summary.status());
        assertEquals(140400L, summary.json().get("totals").get("revenue").asLong());
        assertEquals(1, summary.json().get("daily").size());

        // Khoảng ngày sai hoặc > 92 ngày -> 422
        assertEquals(422, get("/api/reports/summary?from=2026-11-24&to=2026-11-20", admin).status());
        String tooOld = LocalDate.now(BusinessRules.ZONE).minusDays(120).toString();
        assertEquals(422, get("/api/reports/summary?from=" + tooOld + "&to=" + today, admin).status());
    }
}
