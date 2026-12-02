package vn.thanhtinh.restaurant;

import org.junit.jupiter.api.Test;
import vn.thanhtinh.restaurant.config.BusinessRules;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử đặt bàn, kiểm tra overlap biên, tra cứu an toàn, luồng nhân viên
 * và kiểm thử tranh chấp đồng thời (10 request cùng bàn/khung giờ) (J.5, N.2).
 */
class ReservationAndConcurrencyIntegrationTest extends TestBase {

    @Test
    void availabilityBoundaryOverlapLookupAndCustomerCancelFlow() throws Exception {
        String tomorrow = LocalDate.now(BusinessRules.ZONE).plusDays(1).toString();
        ApiResult av = get("/api/tables/availability?date=" + tomorrow + "&time=18:00&partySize=2", null);
        assertEquals(200, av.status());
        assertTrue(av.json().get("tables").size() >= 10);

        long tableId = av.json().get("tables").get(0).get("id").asLong();
        String startTime = av.json().get("startTime").asText();

        // Đặt bàn 18:00–20:00
        ApiResult created = post("/api/reservations", Map.of(
                "tableId", tableId,
                "startTime", startTime,
                "partySize", 2,
                "customerName", "Trần Minh",
                "phone", "0909 123 456"
        ), null);
        assertEquals(201, created.status());
        String code = created.json().get("code").asText();
        assertTrue(code.matches("^TT[A-Z0-9]{6}$"));
        assertEquals("PENDING", created.json().get("status").asText());

        // Khung giờ chồng lấn (19:30–21:30) không còn bàn này; khung biên (20:00–22:00) vẫn còn bàn này
        ApiResult avOverlap = get("/api/tables/availability?date=" + tomorrow + "&time=19:30&partySize=2", null);
        for (var t : avOverlap.json().get("tables")) {
            assertNotEquals(tableId, t.get("id").asLong());
        }
        ApiResult avBoundary = get("/api/tables/availability?date=" + tomorrow + "&time=20:00&partySize=2", null);
        boolean foundAtBoundary = false;
        for (var t : avBoundary.json().get("tables")) {
            if (t.get("id").asLong() == tableId) foundAtBoundary = true;
        }
        assertTrue(foundAtBoundary, "Khung biên 20:00 không chồng lấn [18:00, 20:00) phải khả dụng");

        // Tra cứu sai SĐT -> 404; đúng mã + SĐT -> 200
        assertEquals(404, get("/api/reservations/lookup?code=" + code + "&phone=0911111111", null).status());
        ApiResult lookup = get("/api/reservations/lookup?code=" + code.toLowerCase() + "&phone=0909123456", null);
        assertEquals(200, lookup.status());
        assertTrue(lookup.json().get("canCancel").asBoolean());

        // Khách tự hủy -> giải phóng bàn ngay
        ApiResult cancelled = post("/api/reservations/lookup/cancel", Map.of("code", code, "phone", "0909123456"), null);
        assertEquals(200, cancelled.status());
        assertEquals("CANCELLED", cancelled.json().get("status").asText());

        ApiResult avAfterCancel = get("/api/tables/availability?date=" + tomorrow + "&time=18:00&partySize=2", null);
        boolean freed = false;
        for (var t : avAfterCancel.json().get("tables")) {
            if (t.get("id").asLong() == tableId) freed = true;
        }
        assertTrue(freed, "Bàn phải được giải phóng sau khi khách hủy");
    }

    @Test
    void concurrentBookingsForSameTableAndSlotAllowExactlyOne() throws Exception {
        String tomorrow = LocalDate.now(BusinessRules.ZONE).plusDays(1).toString();
        ApiResult av = get("/api/tables/availability?date=" + tomorrow + "&time=18:00&partySize=4", null);
        long tableId = av.json().get("tables").get(0).get("id").asLong();
        String startTime = av.json().get("startTime").asText();

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                ApiResult res = post("/api/reservations", Map.of(
                        "tableId", tableId,
                        "startTime", startTime,
                        "partySize", 4,
                        "customerName", "Khách đồng thời " + idx,
                        "phone", String.format("09091234%02d", idx)
                ), null);
                return res.status();
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();

        int createdCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int st = f.get(15, TimeUnit.SECONDS);
            if (st == 201) createdCount++;
            else if (st == 409) conflictCount++;
            else fail("Unexpected status during concurrent booking: " + st);
        }
        pool.shutdown();

        assertEquals(1, createdCount, "Chỉ duy nhất 1 giao dịch được phép giữ bàn");
        assertEquals(threads - 1, conflictCount, "9 giao dịch còn lại phải nhận 409 Conflict");

        Integer rowCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM reservations WHERE table_id = ? AND status = 'PENDING'",
                Integer.class, tableId);
        assertEquals(1, rowCount);
    }

    @Test
    void staffConfirmCheckInAndStaleExpiration() throws Exception {
        String staff = loginAsStaff();
        String tomorrow = LocalDate.now(BusinessRules.ZONE).plusDays(1).toString();
        ApiResult av = get("/api/tables/availability?date=" + tomorrow + "&time=12:00&partySize=2&staff=true", staff);
        long tableId = av.json().get("tables").get(0).get("id").asLong();

        // Nhân viên đặt qua điện thoại -> CONFIRMED ngay
        ApiResult phoneBook = post("/api/reservations/staff", Map.of(
                "tableId", tableId,
                "startTime", av.json().get("startTime").asText(),
                "partySize", 2,
                "customerName", "Khách ĐT",
                "phone", "0987654321"
        ), staff);
        assertEquals(201, phoneBook.status());
        assertEquals("CONFIRMED", phoneBook.json().get("status").asText());

        // Chèn một đặt bàn quá hạn +35 phút ở DB để kiểm tra auto-expire
        Long b01Id = jdbcTemplate.queryForObject("SELECT id FROM dining_tables WHERE code = 'B01'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO reservations (code, table_id, party_size, start_time, end_time, customer_name, phone, status, source)
                VALUES ('TTEXPIRE', ?, 2, NOW() - INTERVAL '35 minutes', NOW() + INTERVAL '85 minutes', 'Khach Tre', '0909888777', 'CONFIRMED', 'ONLINE')
                """, b01Id);
        ApiResult list = get("/api/reservations", staff);
        assertEquals(200, list.status());
        String expiredStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM reservations WHERE code = 'TTEXPIRE'", String.class);
        assertEquals("EXPIRED", expiredStatus);
    }
}
