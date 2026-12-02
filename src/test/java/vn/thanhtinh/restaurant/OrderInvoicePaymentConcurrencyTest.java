package vn.thanhtinh.restaurant;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử đơn món, chụp đơn giá snapshot khi giá thực đơn đổi, lập hóa đơn server-side,
 * thanh toán idempotent và tranh chấp thanh toán đồng thời (K.4, N.2).
 */
class OrderInvoicePaymentConcurrencyTest extends TestBase {

    @Test
    void orderPriceSnapshotAndInvoiceTotalsAreImmuneToMenuPriceChanges() throws Exception {
        String staff = loginAsStaff();
        String admin = loginAsAdmin();

        Long tableId = jdbcTemplate.queryForObject("SELECT id FROM dining_tables WHERE code = 'B01'", Long.class);
        Long phoId = jdbcTemplate.queryForObject("SELECT id FROM menu_items WHERE name = 'Phở bò đặc biệt'", Long.class);
        Long offId = jdbcTemplate.queryForObject("SELECT id FROM menu_items WHERE status = 'UNAVAILABLE' LIMIT 1", Long.class);

        // Mở bàn vãng lai; mở lần 2 bị chặn 409
        ApiResult opened = post("/api/orders/walk-in", Map.of("tableId", tableId, "guests", 2), staff);
        assertEquals(201, opened.status());
        long orderId = opened.json().get("id").asLong();
        assertEquals(409, post("/api/orders/walk-in", Map.of("tableId", tableId, "guests", 2), staff).status());

        // Gọi món ngừng bán -> 409
        assertEquals(409, post("/api/orders/" + orderId + "/items", Map.of("menuItemId", offId, "quantity", 1), staff).status());

        // Gọi Phở (85.000đ) x 2 (gộp dòng khi gọi 2 lần)
        post("/api/orders/" + orderId + "/items", Map.of("menuItemId", phoId, "quantity", 1), staff);
        ApiResult added = post("/api/orders/" + orderId + "/items", Map.of("menuItemId", phoId, "quantity", 1), staff);
        assertEquals(200, added.status());
        assertEquals(1, added.json().get("items").size());
        assertEquals(2, added.json().get("items").get(0).get("quantity").asInt());
        assertEquals(85000L, added.json().get("items").get(0).get("unitPriceSnapshot").asLong());

        // Admin đổi giá Phở lên 120.000đ -> đơn cũ vẫn giữ snapshot 85.000đ!
        assertEquals(200, patch("/api/menu-items/" + phoId, Map.of(
                "name", "Phở bò đặc biệt",
                "category", "Món chính",
                "price", 120000,
                "icon", "🍜",
                "description", "Giá mới"
        ), admin).status());

        ApiResult detail = get("/api/orders/tables/" + tableId, staff);
        assertEquals(85000L, detail.json().get("order").get("items").get(0).get("unitPriceSnapshot").asLong());
        assertEquals(170000L, detail.json().get("order").get("subtotal").asLong());

        // Lập hóa đơn (tính VAT 8% = 13.600 -> 183.600đ); gọi lại trả cùng hóa đơn (không lập lặp)
        ApiResult inv1 = post("/api/invoices/from-order/" + orderId, null, staff);
        ApiResult inv2 = post("/api/invoices/from-order/" + orderId, null, staff);
        assertEquals(200, inv1.status());
        assertEquals(inv1.json().get("id").asLong(), inv2.json().get("id").asLong());
        assertEquals(170000L, inv1.json().get("subtotal").asLong());
        assertEquals(13600L, inv1.json().get("vatAmount").asLong());
        assertEquals(183600L, inv1.json().get("total").asLong());

        // Không được thêm món sau khi đã lập hóa đơn -> 409
        assertEquals(409, post("/api/orders/" + orderId + "/items", Map.of("menuItemId", phoId, "quantity", 1), staff).status());

        long invId = inv1.json().get("id").asLong();
        // Tiền mặt thiếu -> 422
        assertEquals(422, post("/api/invoices/" + invId + "/pay",
                Map.of("method", "CASH", "receivedAmount", 100000, "idempotencyKey", "k-fail"), staff).status());

        // Thanh toán tiền mặt 200.000đ -> thối 16.400đ; gửi lặp cùng key -> 200; khác key -> 409
        ApiResult paid = post("/api/invoices/" + invId + "/pay",
                Map.of("method", "CASH", "receivedAmount", 200000, "idempotencyKey", "k-ok-1"), staff);
        assertEquals(200, paid.status());
        assertEquals("PAID", paid.json().get("status").asText());
        assertEquals(16400L, paid.json().get("changeAmount").asLong());

        ApiResult idempotentRetry = post("/api/invoices/" + invId + "/pay",
                Map.of("method", "CASH", "receivedAmount", 200000, "idempotencyKey", "k-ok-1"), staff);
        assertEquals(200, idempotentRetry.status());

        ApiResult secondAttempt = post("/api/invoices/" + invId + "/pay",
                Map.of("method", "CARD", "idempotencyKey", "k-ok-2"), staff);
        assertEquals(409, secondAttempt.status());

        // Bàn B01 được giải phóng về trống
        ApiResult detailAfter = get("/api/orders/tables/" + tableId, staff);
        assertTrue(detailAfter.json().get("order").isNull());
    }

    @Test
    void concurrentPaymentsWithDistinctKeysAllowExactlyOne() throws Exception {
        String staff = loginAsStaff();
        Long tableId = jdbcTemplate.queryForObject("SELECT id FROM dining_tables WHERE code = 'B03'", Long.class);
        Long menuId = jdbcTemplate.queryForObject("SELECT id FROM menu_items WHERE status = 'AVAILABLE' LIMIT 1", Long.class);

        long orderId = post("/api/orders/walk-in", Map.of("tableId", tableId, "guests", 2), staff).json().get("id").asLong();
        post("/api/orders/" + orderId + "/items", Map.of("menuItemId", menuId, "quantity", 2), staff);
        long invId = post("/api/invoices/from-order/" + orderId, null, staff).json().get("id").asLong();

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return post("/api/invoices/" + invId + "/pay",
                        Map.of("method", "TRANSFER", "idempotencyKey", "concurrent-key-" + idx), staff).status();
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();

        int okCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int st = f.get(15, TimeUnit.SECONDS);
            if (st == 200) okCount++;
            else if (st == 409) conflictCount++;
            else fail("Unexpected payment status: " + st);
        }
        pool.shutdown();

        assertEquals(1, okCount);
        assertEquals(threads - 1, conflictCount);

        Integer logCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_logs WHERE invoice_id = ?", Integer.class, invId);
        assertEquals(1, logCount);
    }
}
