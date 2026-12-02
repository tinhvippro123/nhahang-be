package vn.thanhtinh.restaurant.config;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Quy tắc nghiệp vụ thống nhất giữa FE – BE – DB (C.3, J.1).
 */
public final class BusinessRules {

    private BusinessRules() {
    }

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static final LocalTime OPEN_TIME = LocalTime.of(10, 0);
    public static final LocalTime LAST_START_TIME = LocalTime.of(20, 0);
    public static final int SLOT_STEP_MINUTES = 30;
    public static final int DURATION_MINUTES = 120;
    public static final int MAX_PARTY_SIZE = 20;
    public static final int MAX_DAYS_AHEAD = 30;
    public static final int MIN_LEAD_MINUTES = 30;
    public static final int GRACE_MINUTES = 30;
    public static final int UPCOMING_WINDOW_MINUTES = 120;
    public static final int MAX_REPORT_RANGE_DAYS = 92;

    public static final BigDecimal VAT_RATE = new BigDecimal("0.0800");
    public static final long MIN_MENU_PRICE = 1_000L;
    public static final long MAX_MENU_PRICE = 10_000_000L;

    public static final Pattern PHONE_PATTERN = Pattern.compile("^(0|\\+84)(3|5|7|8|9)\\d{8}$");
    public static final Pattern TABLE_CODE_PATTERN = Pattern.compile("^[A-Z]{1,2}\\d{2}$");
    public static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    public static final List<String> TABLE_AREAS = List.of("Tầng 1", "Tầng 2", "Sân vườn", "Phòng VIP");
    public static final List<String> MENU_CATEGORIES = List.of("Khai vị", "Món chính", "Lẩu", "Hải sản", "Tráng miệng", "Đồ uống");
    public static final Set<String> PAYMENT_METHODS = Set.of("CASH", "CARD", "TRANSFER");
    public static final Set<String> OCCUPYING_RESERVATION_STATUSES = Set.of("PENDING", "CONFIRMED", "CHECKED_IN");
    public static final Set<String> ACTIVE_ORDER_STATUSES = Set.of("OPEN", "INVOICED");

    public static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public static String reservationStatusLabel(String status) {
        return switch (status) {
            case "PENDING" -> "Chờ xác nhận";
            case "CONFIRMED" -> "Đã xác nhận";
            case "CHECKED_IN" -> "Đã nhận bàn";
            case "COMPLETED" -> "Hoàn tất";
            case "CANCELLED" -> "Đã hủy";
            case "EXPIRED" -> "Không đến / Hết hạn";
            default -> status;
        };
    }

    public static String normalizePhone(String raw) {
        if (raw == null) return "";
        String cleaned = raw.replaceAll("[\\s.-]", "");
        if (cleaned.startsWith("+84")) {
            return "0" + cleaned.substring(3);
        }
        return cleaned;
    }

    public static String normalizeCode(String raw) {
        if (raw == null) return "";
        return raw.trim().toUpperCase().replaceAll("[\\s-]", "");
    }
}
