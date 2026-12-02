package vn.thanhtinh.restaurant;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.thanhtinh.restaurant.service.DevDataSeeder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class TestBase {

    @LocalServerPort
    protected int port;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected DevDataSeeder seeder;

    protected final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void resetCleanTestDb() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE payment_logs, invoices, order_items, orders,
                reservation_histories, reservations, menu_items, dining_tables,
                user_sessions, user_roles, users, roles
                RESTART IDENTITY CASCADE
                """);
        seeder.seedUsersAndRoles();
        seeder.seedTables();
        seeder.seedMenuItems();
    }

    protected String url(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    protected ApiResult request(String method, String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url(path)))
                .header("Accept", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            String json = body instanceof String s ? s : objectMapper.writeValueAsString(body);
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> res = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        JsonNode node = (res.body() == null || res.body().isBlank()) ? null : objectMapper.readTree(res.body());
        return new ApiResult(res.statusCode(), node, res.body(), res.headers().firstValue("X-Trace-Id").orElse(null));
    }

    protected ApiResult get(String path, String token) throws Exception {
        return request("GET", path, null, token);
    }

    protected ApiResult post(String path, Object body, String token) throws Exception {
        return request("POST", path, body, token);
    }

    protected ApiResult patch(String path, Object body, String token) throws Exception {
        return request("PATCH", path, body, token);
    }

    protected String loginAsAdmin() throws Exception {
        return login("admin", "admin123");
    }

    protected String loginAsStaff() throws Exception {
        return login("nhanvien", "nhanvien123");
    }

    protected String login(String username, String password) throws Exception {
        ApiResult res = post("/api/auth/login", Map.of("username", username, "password", password), null);
        if (res.status() != 200) {
            throw new IllegalStateException("Login failed: " + res.status() + " " + res.raw());
        }
        return res.json().get("token").asText();
    }

    public record ApiResult(int status, JsonNode json, String raw, String traceId) {}
}
