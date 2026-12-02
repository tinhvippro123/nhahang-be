package vn.thanhtinh.restaurant;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.thanhtinh.restaurant.config.AppProperties;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử đăng nhập, băm mật khẩu BCrypt, phiên, đăng xuất và phân quyền RBAC FE-BE (H.4, N.3).
 */
class AuthAndSecurityIntegrationTest extends TestBase {

    @Autowired
    private AppProperties appProperties;

    @Test
    void loginStoresBcryptHashAndEnforcesSameErrorForUnknownOrWrongPassword() throws Exception {
        String hash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE username = 'admin'", String.class);
        assertNotNull(hash);
        assertTrue(hash.startsWith("$2"));
        assertFalse(hash.contains("admin123"));

        ApiResult wrongPass = post("/api/auth/login", Map.of("username", "admin", "password", "wrongpass"), null);
        ApiResult unknownUser = post("/api/auth/login", Map.of("username", "khongtontai", "password", "wrongpass"), null);
        assertEquals(401, wrongPass.status());
        assertEquals(401, unknownUser.status());
        assertEquals(wrongPass.json().get("message").asText(), unknownUser.json().get("message").asText());
        assertNotNull(wrongPass.traceId());
    }

    @Test
    void meAndLogoutRevokesTokenImmediately() throws Exception {
        String token = loginAsAdmin();

        ApiResult me = get("/api/auth/me", token);
        assertEquals(200, me.status());
        assertEquals("ADMIN", me.json().get("role").asText());

        ApiResult out = post("/api/auth/logout", null, token);
        assertEquals(200, out.status());

        // Token sau khi đăng xuất phải bị từ chối ngay
        ApiResult meAfter = get("/api/auth/me", token);
        assertEquals(401, meAfter.status());
        ApiResult tablesAfter = get("/api/tables", token);
        assertEquals(401, tablesAfter.status());
    }

    @Test
    void expiredOrTamperedJwtIsRejectedWith401() throws Exception {
        String expired = Jwts.builder()
                .subject("admin")
                .id("fake-session")
                .claim("uid", 1L)
                .claim("role", "ADMIN")
                .issuedAt(Date.from(Instant.now().minus(10, ChronoUnit.HOURS)))
                .expiration(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))
                .signWith(Keys.hmacShaKeyFor(appProperties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertEquals(401, get("/api/auth/me", expired).status());
        assertEquals(401, get("/api/tables", "not.a.valid.jwt").status());
        assertEquals(401, get("/api/reservations", null).status());
        assertEquals(401, get("/api/tables/availability?date=2027-01-01&time=18:00&partySize=2&staff=true", null).status());
    }

    @Test
    void staffCannotAccessAdminOnlyEndpoints() throws Exception {
        String staffToken = loginAsStaff();

        // Nhân viên được xem đặt bàn, sơ đồ bàn, hóa đơn
        assertEquals(200, get("/api/reservations", staffToken).status());
        assertEquals(200, get("/api/orders/floor", staffToken).status());
        assertEquals(200, get("/api/invoices", staffToken).status());

        // Nhân viên bị chặn 403 trên các API chỉ dành cho Quản lý
        assertEquals(403, get("/api/reports/dashboard", staffToken).status());
        assertEquals(403, get("/api/reports/summary?from=2026-11-01&to=2026-11-24", staffToken).status());
        assertEquals(403, post("/api/tables", Map.of("code", "B99", "area", "Tầng 1", "capacity", 4), staffToken).status());
        assertEquals(403, post("/api/menu-items", Map.of("name", "Món mới", "category", "Khai vị", "price", 50000), staffToken).status());
        assertEquals(403, post("/api/dev/reset", null, staffToken).status());
    }
}
