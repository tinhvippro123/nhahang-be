package vn.thanhtinh.restaurant.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chạy các script SQL có đánh số phiên bản từ classpath:db/migration/V*.sql
 * bằng JDBC thuần (không phụ thuộc JpaTransactionManager) trước khi Hibernate validate schema (E.4 / G.3).
 */
@Component("sqlMigrationRunner")
public class SqlMigrationRunner {

    private static final Logger log = LoggerFactory.getLogger(SqlMigrationRunner.class);
    private static final Pattern VERSION_PATTERN = Pattern.compile("^(V\\d+)__(.+)\\.sql$");
    private static final long MIGRATION_LOCK_KEY = 2026112401L;

    private final DataSource dataSource;

    public SqlMigrationRunner(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @PostConstruct
    public void migrate() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:db/migration/V*.sql");
        List<Resource> sorted = Arrays.stream(resources)
                .filter(r -> r.getFilename() != null && VERSION_PATTERN.matcher(r.getFilename()).matches())
                .sorted(Comparator.comparingInt(r -> extractVersionNum(r.getFilename())))
                .toList();

        if (sorted.isEmpty()) {
            log.warn("Không tìm thấy file migration SQL nào trong classpath:db/migration/");
            return;
        }

        try (Connection lockConn = dataSource.getConnection()) {
            lockConn.setAutoCommit(true);
            try (Statement st = lockConn.createStatement()) {
                st.execute("SELECT pg_advisory_lock(" + MIGRATION_LOCK_KEY + ")");
            }
            try {
                try (Statement st = lockConn.createStatement()) {
                    st.execute("""
                        CREATE TABLE IF NOT EXISTS schema_migrations (
                            version VARCHAR(50) PRIMARY KEY,
                            description VARCHAR(200) NOT NULL,
                            checksum VARCHAR(64) NOT NULL,
                            applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                        )
                        """);
                }

                for (Resource resource : sorted) {
                    String filename = resource.getFilename();
                    Matcher m = VERSION_PATTERN.matcher(filename);
                    if (!m.matches()) continue;
                    String version = m.group(1);
                    String description = m.group(2).replace('_', ' ');
                    String sql = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                    String checksum = sha256(sql);

                    String existingChecksum = null;
                    try (PreparedStatement ps = lockConn.prepareStatement(
                            "SELECT checksum FROM schema_migrations WHERE version = ?")) {
                        ps.setString(1, version);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                existingChecksum = rs.getString("checksum");
                            }
                        }
                    }

                    if (existingChecksum != null) {
                        if (!existingChecksum.equals(checksum)) {
                            throw new IllegalStateException(
                                    "Migration " + filename + " đã bị thay đổi checksum sau khi áp dụng! Hãy tạo file V mới."
                            );
                        }
                        continue;
                    }

                    log.info("Đang chạy SQL migration {} ({})", version, description);
                    try (Connection txConn = dataSource.getConnection()) {
                        txConn.setAutoCommit(false);
                        try {
                            ScriptUtils.executeSqlScript(txConn, resource);
                            try (PreparedStatement ins = txConn.prepareStatement(
                                    "INSERT INTO schema_migrations (version, description, checksum) VALUES (?, ?, ?)")) {
                                ins.setString(1, version);
                                ins.setString(2, description);
                                ins.setString(3, checksum);
                                ins.executeUpdate();
                            }
                            txConn.commit();
                        } catch (Exception ex) {
                            txConn.rollback();
                            throw ex;
                        }
                    }
                }
            } finally {
                try (Statement st = lockConn.createStatement()) {
                    st.execute("SELECT pg_advisory_unlock(" + MIGRATION_LOCK_KEY + ")");
                }
            }
        }
    }

    private static int extractVersionNum(String filename) {
        Matcher m = VERSION_PATTERN.matcher(filename);
        if (!m.matches()) return Integer.MAX_VALUE;
        return Integer.parseInt(m.group(1).substring(1));
    }

    private static String sha256(String content) throws Exception {
        String normalized = content.replace("\r\n", "\n");
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }
}
