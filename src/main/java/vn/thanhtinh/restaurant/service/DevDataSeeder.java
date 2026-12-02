package vn.thanhtinh.restaurant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.AppProperties;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.entity.*;
import vn.thanhtinh.restaurant.repository.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Nạp dữ liệu giả (mock/dev seed) cho môi trường phát triển (E.5).
 * Không dùng mật khẩu rõ trong DB; luôn băm bằng BCrypt.
 */
@Component
public class DevDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private static final List<String> CUSTOMER_NAMES = List.of(
            "Nguyễn Văn An", "Trần Thị Bình", "Lê Hoàng Cường", "Phạm Minh Dũng", "Hoàng Thị Mai",
            "Võ Quốc Huy", "Đặng Thu Trang", "Bùi Gia Bảo", "Đỗ Ngọc Hân", "Ngô Thanh Tùng",
            "Dương Khánh Linh", "Lý Minh Khoa", "Huỳnh Thảo Vy", "Phan Đức Thịnh", "Trương Mỹ Duyên",
            "Mai Anh Tuấn", "Cao Thị Yến", "Đinh Công Phát", "Tạ Bảo Ngọc", "Lâm Nhật Nam"
    );

    private static final List<String> RESERVATION_NOTES = List.of(
            "Tổ chức sinh nhật, xin bàn yên tĩnh",
            "Có trẻ em, cần ghế em bé",
            "Khách dị ứng hải sản",
            "Muốn ngồi gần cửa sổ",
            "Tiếp khách công ty",
            "Kỷ niệm ngày cưới"
    );

    private final AppProperties appProperties;
    private final JdbcTemplate jdbcTemplate;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final DiningTableRepository tableRepository;
    private final MenuItemRepository menuItemRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationHistoryRepository historyRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentLogRepository paymentLogRepository;
    private final PasswordEncoder passwordEncoder;

    public DevDataSeeder(
            AppProperties appProperties,
            JdbcTemplate jdbcTemplate,
            RoleRepository roleRepository,
            UserRepository userRepository,
            DiningTableRepository tableRepository,
            MenuItemRepository menuItemRepository,
            ReservationRepository reservationRepository,
            ReservationHistoryRepository historyRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            InvoiceRepository invoiceRepository,
            PaymentLogRepository paymentLogRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.appProperties = appProperties;
        this.jdbcTemplate = jdbcTemplate;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.tableRepository = tableRepository;
        this.menuItemRepository = menuItemRepository;
        this.reservationRepository = reservationRepository;
        this.historyRepository = historyRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentLogRepository = paymentLogRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!appProperties.getSeed().isEnabled()) {
            return;
        }
        if (userRepository.count() == 0) {
            seedAll(false);
        } else {
            backfillMenuImages();
        }
    }

    @Transactional
    public void backfillMenuImages() {
        Map<String, String> imageMap = defaultMenuImageUrls();
        List<MenuItem> all = menuItemRepository.findAll();
        boolean changed = false;
        for (MenuItem item : all) {
            if (item.getImageUrl() == null || item.getImageUrl().isBlank()) {
                String url = imageMap.get(item.getName());
                if (url != null) {
                    item.setImageUrl(url);
                    menuItemRepository.save(item);
                    changed = true;
                }
            }
        }
        if (changed) {
            log.info("Đã cập nhật ảnh thật mặc định cho các món ăn trong thực đơn.");
        }
    }

    @Transactional
    public void resetAndReseed() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE payment_logs, invoices, order_items, orders,
                reservation_histories, reservations, menu_items, dining_tables
                RESTART IDENTITY CASCADE
                """);
        seedOperationalData();
        log.info("Đã khôi phục dữ liệu mẫu (giữ nguyên tài khoản và phiên đăng nhập).");
    }

    @Transactional
    public void seedAll(boolean clearUsers) {
        if (clearUsers) {
            jdbcTemplate.execute("""
                    TRUNCATE TABLE payment_logs, invoices, order_items, orders,
                    reservation_histories, reservations, menu_items, dining_tables,
                    user_sessions, user_roles, users, roles
                    RESTART IDENTITY CASCADE
                    """);
        }
        seedUsersAndRoles();
        seedOperationalData();
        log.info("Đã nạp xong dữ liệu giả cho môi trường dev/test.");
    }

    public void seedUsersAndRoles() {
        Role adminRole = roleRepository.findByName("ADMIN").orElseGet(() -> {
            Role r = new Role();
            r.setName("ADMIN");
            return roleRepository.save(r);
        });
        Role staffRole = roleRepository.findByName("STAFF").orElseGet(() -> {
            Role r = new Role();
            r.setName("STAFF");
            return roleRepository.save(r);
        });

        if (userRepository.findByUsernameIgnoreCase("admin").isEmpty()) {
            User admin = new User();
            admin.setUsername("admin");
            admin.setPasswordHash(passwordEncoder.encode("admin123"));
            admin.setFullName("Lê Thanh Tính");
            admin.setActive(true);
            admin.setRoles(Set.of(adminRole));
            userRepository.save(admin);
        }
        if (userRepository.findByUsernameIgnoreCase("nhanvien").isEmpty()) {
            User staff = new User();
            staff.setUsername("nhanvien");
            staff.setPasswordHash(passwordEncoder.encode("nhanvien123"));
            staff.setFullName("Nguyễn Thu Hà");
            staff.setActive(true);
            staff.setRoles(Set.of(staffRole));
            userRepository.save(staff);
        }
    }

    private void seedOperationalData() {
        List<DiningTable> tables = seedTables();
        List<MenuItem> menuItems = seedMenuItems();
        List<DiningTable> activeTables = tables.stream().filter(t -> "ACTIVE".equals(t.getStatus())).toList();
        List<MenuItem> sellable = menuItems.stream().filter(m -> "AVAILABLE".equals(m.getStatus())).toList();

        Random rand = new Random(20261124L);
        String staffName = "Nguyễn Thu Hà";
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(BusinessRules.ZONE);

        List<String> slots = List.of("11:00", "11:30", "12:00", "12:30", "13:00", "17:30", "18:00", "18:30", "19:00", "19:30", "20:00");
        List<Reservation> createdReservations = new ArrayList<>();
        Set<String> usedCodes = new HashSet<>();

        for (int off = -14; off <= 6; off++) {
            LocalDate date = today.plusDays(off);
            int count = off == 0 ? 14 : 5 + rand.nextInt(6);
            for (int i = 0; i < count; i++) {
                LocalTime slot = LocalTime.parse(slots.get(rand.nextInt(slots.size())));
                Instant start = ZonedDateTime.of(date, slot, BusinessRules.ZONE).toInstant();
                Instant end = start.plus(BusinessRules.DURATION_MINUTES, ChronoUnit.MINUTES);
                int partySize = 1 + rand.nextInt(8);

                DiningTable free = activeTables.stream()
                        .filter(t -> t.getCapacity() >= partySize)
                        .sorted(Comparator.comparingInt(DiningTable::getCapacity))
                        .filter(t -> createdReservations.stream().noneMatch(r ->
                                r.getTableId().equals(t.getId())
                                        && BusinessRules.OCCUPYING_RESERVATION_STATUSES.contains(r.getStatus())
                                        && start.isBefore(r.getEndTime())
                                        && r.getStartTime().isBefore(end)))
                        .findFirst().orElse(null);
                if (free == null) continue;

                String status;
                if (end.isBefore(now)) {
                    double x = rand.nextDouble();
                    status = x < 0.76 ? "COMPLETED" : (x < 0.90 ? "CANCELLED" : "EXPIRED");
                } else if (!start.isAfter(now)) {
                    status = "CHECKED_IN";
                } else {
                    double x = rand.nextDouble();
                    status = x < 0.45 ? "PENDING" : (x < 0.93 ? "CONFIRMED" : "CANCELLED");
                }

                Instant createdAt = start.minus(6 + rand.nextInt(91), ChronoUnit.HOURS);
                if (createdAt.isAfter(now)) createdAt = now.minus(10 + rand.nextInt(290), ChronoUnit.MINUTES);
                String source = rand.nextDouble() < 0.8 ? "ONLINE" : "PHONE";

                String code;
                do {
                    StringBuilder sb = new StringBuilder("TT");
                    for (int k = 0; k < 6; k++) sb.append(BusinessRules.CODE_CHARS.charAt(rand.nextInt(BusinessRules.CODE_CHARS.length())));
                    code = sb.toString();
                } while (!usedCodes.add(code));

                Reservation r = new Reservation();
                r.setCode(code);
                r.setTableId(free.getId());
                r.setPartySize(partySize);
                r.setStartTime(start);
                r.setEndTime(end);
                r.setCustomerName(CUSTOMER_NAMES.get(rand.nextInt(CUSTOMER_NAMES.size())));
                r.setPhone("09" + (10000000 + rand.nextInt(90000000)));
                r.setEmail("");
                r.setNote(rand.nextDouble() < 0.3 ? RESERVATION_NOTES.get(rand.nextInt(RESERVATION_NOTES.size())) : "");
                r.setStatus(status);
                r.setSource(source);
                r.setCreatedAt(createdAt);

                List<ReservationHistory> hist = new ArrayList<>();
                hist.add(buildHist("PENDING", createdAt, "ONLINE".equals(source) ? "Khách hàng" : staffName, ""));
                if (Set.of("CONFIRMED", "CHECKED_IN", "COMPLETED", "EXPIRED").contains(status)) {
                    hist.add(buildHist("CONFIRMED", createdAt.plus(20, ChronoUnit.MINUTES), staffName, ""));
                }
                if (Set.of("CHECKED_IN", "COMPLETED").contains(status)) {
                    hist.add(buildHist("CHECKED_IN", start, staffName, ""));
                }
                if ("COMPLETED".equals(status)) {
                    hist.add(buildHist("COMPLETED", end.minus(10, ChronoUnit.MINUTES), staffName, ""));
                } else if ("CANCELLED".equals(status)) {
                    hist.add(buildHist("CANCELLED", createdAt.plus(60, ChronoUnit.MINUTES), "Khách hàng", "Khách báo bận"));
                } else if ("EXPIRED".equals(status)) {
                    hist.add(buildHist("EXPIRED", start.plus(30, ChronoUnit.MINUTES), "Hệ thống", "Quá giờ hẹn, khách không đến"));
                }
                Instant updatedAt = hist.getLast().getChangedAt();
                r.setUpdatedAt(updatedAt);
                r = reservationRepository.save(r);
                createdReservations.add(r);

                for (ReservationHistory h : hist) {
                    h.setReservationId(r.getId());
                    historyRepository.save(h);
                }

                if ("COMPLETED".equals(status)) {
                    createPaidOrder(free.getId(), r.getId(), start, end.minus(10, ChronoUnit.MINUTES), partySize, staffName, sellable, rand);
                } else if ("CHECKED_IN".equals(status)) {
                    createOpenOrder(free.getId(), r.getId(), start, partySize, staffName, sellable, rand, 2 + rand.nextInt(4));
                }
            }
        }

        // Khách vãng lai đã thanh toán 30 ngày gần nhất
        List<String> mins = List.of("00", "15", "30", "45");
        for (int off = -30; off <= 0; off++) {
            LocalDate date = today.plusDays(off);
            int count = 5 + rand.nextInt(6);
            for (int i = 0; i < count; i++) {
                LocalTime t = LocalTime.of(11 + rand.nextInt(11), Integer.parseInt(mins.get(rand.nextInt(mins.size()))));
                Instant paidAt = ZonedDateTime.of(date, t, BusinessRules.ZONE).toInstant();
                if (paidAt.isAfter(now)) continue;
                DiningTable tbl = activeTables.get(rand.nextInt(activeTables.size()));
                createPaidOrder(tbl.getId(), null, paidAt.minus(75, ChronoUnit.MINUTES), paidAt, 1 + rand.nextInt(6), staffName, sellable, rand);
            }
        }

        // Chuyển 1 đơn OPEN sang INVOICED (chờ thanh toán)
        List<Order> openOrders = orderRepository.findByStatusIn(List.of("OPEN"));
        if (!openOrders.isEmpty()) {
            Order o = openOrders.getFirst();
            List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(o.getId());
            if (!items.isEmpty()) {
                OrderService.Totals totals = OrderService.computeTotals(items);
                Invoice inv = new Invoice();
                inv.setCode("TMP-INV");
                inv.setOrderId(o.getId());
                inv.setTableId(o.getTableId());
                inv.setSubtotal(BigDecimal.valueOf(totals.subtotal()));
                inv.setVatRate(totals.vatRate());
                inv.setVatAmount(BigDecimal.valueOf(totals.vatAmount()));
                inv.setTotal(BigDecimal.valueOf(totals.total()));
                inv.setStatus("UNPAID");
                inv.setCreatedAt(now.minus(8, ChronoUnit.MINUTES));
                inv.setCreatedBy(staffName);
                inv = invoiceRepository.saveAndFlush(inv);
                inv.setCode(String.format("HD%05d", inv.getId()));
                invoiceRepository.save(inv);
                o.setStatus("INVOICED");
                orderRepository.save(o);
            }
        }

        // Một bàn khách vãng lai đang phục vụ
        Set<Long> busyTables = new HashSet<>();
        orderRepository.findByStatusIn(BusinessRules.ACTIVE_ORDER_STATUSES).forEach(o -> busyTables.add(o.getTableId()));
        Instant soon = now.plus(BusinessRules.UPCOMING_WINDOW_MINUTES, ChronoUnit.MINUTES);
        DiningTable walkInTable = activeTables.stream()
                .filter(t -> !busyTables.contains(t.getId()) && createdReservations.stream().noneMatch(r ->
                        r.getTableId().equals(t.getId())
                                && Set.of("PENDING", "CONFIRMED").contains(r.getStatus())
                                && r.getStartTime().isBefore(soon)
                                && now.isBefore(r.getEndTime())))
                .findFirst().orElse(null);
        if (walkInTable != null) {
            createOpenOrder(walkInTable.getId(), null, now.minus(25, ChronoUnit.MINUTES), 3, staffName, sellable, rand, 3);
        }
    }

    private Order createOpenOrder(
            Long tableId, Long reservationId, Instant openedAt, int guests, String staffName,
            List<MenuItem> sellable, Random rand, int count
    ) {
        Order o = new Order();
        o.setTableId(tableId);
        o.setReservationId(reservationId);
        o.setGuests(guests);
        o.setStatus("OPEN");
        o.setOpenedAt(openedAt);
        o.setCreatedBy(staffName);
        o = orderRepository.save(o);
        addRandomItems(o.getId(), sellable, rand, count);
        return o;
    }

    private void createPaidOrder(
            Long tableId, Long reservationId, Instant openedAt, Instant paidAt, int guests, String staffName,
            List<MenuItem> sellable, Random rand
    ) {
        Order o = new Order();
        o.setTableId(tableId);
        o.setReservationId(reservationId);
        o.setGuests(guests);
        o.setStatus("PAID");
        o.setOpenedAt(openedAt);
        o.setCreatedBy(staffName);
        o = orderRepository.save(o);

        List<OrderItem> items = addRandomItems(o.getId(), sellable, rand, 2 + rand.nextInt(5));
        OrderService.Totals totals = OrderService.computeTotals(items);
        List<String> methods = List.of("CASH", "CASH", "CARD", "TRANSFER", "TRANSFER");
        String method = methods.get(rand.nextInt(methods.size()));
        long received = "CASH".equals(method)
                ? ((totals.total() + 49_999L) / 50_000L) * 50_000L
                : totals.total();

        Invoice inv = new Invoice();
        inv.setCode("TMP-" + o.getId());
        inv.setOrderId(o.getId());
        inv.setTableId(tableId);
        inv.setSubtotal(BigDecimal.valueOf(totals.subtotal()));
        inv.setVatRate(totals.vatRate());
        inv.setVatAmount(BigDecimal.valueOf(totals.vatAmount()));
        inv.setTotal(BigDecimal.valueOf(totals.total()));
        inv.setStatus("PAID");
        inv.setPaymentMethod(method);
        inv.setReceivedAmount(BigDecimal.valueOf(received));
        inv.setChangeAmount(BigDecimal.valueOf(received - totals.total()));
        inv.setCreatedAt(paidAt.minus(5, ChronoUnit.MINUTES));
        inv.setPaidAt(paidAt);
        inv.setCreatedBy(staffName);
        inv.setPaidBy(staffName);
        inv.setIdempotencyKey("seed-" + o.getId());
        inv = invoiceRepository.saveAndFlush(inv);
        inv.setCode(String.format("HD%05d", inv.getId()));
        inv = invoiceRepository.save(inv);

        PaymentLog pl = new PaymentLog();
        pl.setInvoiceId(inv.getId());
        pl.setAmount(inv.getTotal());
        pl.setMethod(method);
        pl.setPaidAt(paidAt);
        pl.setPaidBy(staffName);
        pl.setIdempotencyKey(inv.getIdempotencyKey());
        paymentLogRepository.save(pl);
    }

    private List<OrderItem> addRandomItems(Long orderId, List<MenuItem> sellable, Random rand, int count) {
        Set<Long> used = new HashSet<>();
        List<OrderItem> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            MenuItem m = sellable.get(rand.nextInt(sellable.size()));
            if (!used.add(m.getId())) continue;
            OrderItem item = new OrderItem();
            item.setOrderId(orderId);
            item.setMenuItemId(m.getId());
            item.setItemName(m.getName());
            item.setItemIcon(m.getIcon());
            item.setQuantity(1 + rand.nextInt(3));
            item.setUnitPriceSnapshot(m.getPrice());
            out.add(orderItemRepository.save(item));
        }
        return out;
    }

    private static ReservationHistory buildHist(String status, Instant at, String actor, String note) {
        ReservationHistory h = new ReservationHistory();
        h.setStatus(status);
        h.setChangedAt(at);
        h.setActor(actor);
        h.setNote(note);
        return h;
    }

    public List<DiningTable> seedTables() {
        record T(String code, String area, int cap, String status, String note) {}
        List<T> defs = List.of(
                new T("B01", "Tầng 1", 2, "ACTIVE", "Cạnh cửa sổ"),
                new T("B02", "Tầng 1", 2, "ACTIVE", ""),
                new T("B03", "Tầng 1", 4, "ACTIVE", ""),
                new T("B04", "Tầng 1", 4, "ACTIVE", ""),
                new T("B05", "Tầng 1", 4, "ACTIVE", ""),
                new T("B06", "Tầng 1", 6, "ACTIVE", "Bàn tròn"),
                new T("B07", "Tầng 2", 4, "ACTIVE", ""),
                new T("B08", "Tầng 2", 4, "ACTIVE", ""),
                new T("B09", "Tầng 2", 6, "ACTIVE", ""),
                new T("B10", "Tầng 2", 6, "ACTIVE", ""),
                new T("B11", "Tầng 2", 8, "ACTIVE", "Bàn dài"),
                new T("S01", "Sân vườn", 4, "ACTIVE", ""),
                new T("S02", "Sân vườn", 4, "ACTIVE", ""),
                new T("S03", "Sân vườn", 6, "INACTIVE", "Đang sửa mái che"),
                new T("V01", "Phòng VIP", 10, "ACTIVE", "Có máy chiếu"),
                new T("V02", "Phòng VIP", 12, "ACTIVE", "Có karaoke")
        );
        List<DiningTable> out = new ArrayList<>();
        for (T d : defs) {
            DiningTable t = new DiningTable();
            t.setCode(d.code());
            t.setArea(d.area());
            t.setCapacity(d.cap());
            t.setStatus(d.status());
            t.setNote(d.note());
            t.setCreatedAt(Instant.now().minus(90, ChronoUnit.DAYS));
            out.add(tableRepository.save(t));
        }
        return out;
    }

    private static Map<String, String> defaultMenuImageUrls() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("Gỏi cuốn tôm thịt", "/images/menu/goi-cuon.jpg");
        map.put("Chả giò rế", "/images/menu/cha-gio.jpg");
        map.put("Gỏi ngó sen tôm thịt", "/images/menu/goi-ngo-sen.jpg");
        map.put("Súp cua trứng bắc thảo", "/images/menu/sup-cua.jpg");
        map.put("Phở bò đặc biệt", "/images/menu/pho-bo.jpg");
        map.put("Bún chả Hà Nội", "/images/menu/bun-cha.jpg");
        map.put("Cơm tấm sườn bì chả", "/images/menu/com-tam.jpg");
        map.put("Cá kho tộ", "/images/menu/ca-kho-to.jpg");
        map.put("Bò lúc lắc", "/images/menu/bo-luc-lac.jpg");
        map.put("Gà nướng lá chanh", "/images/menu/ga-nuong.jpg");
        map.put("Lẩu Thái hải sản", "/images/menu/lau-thai.jpg");
        map.put("Lẩu mắm miền Tây", "/images/menu/lau-mam.jpg");
        map.put("Lẩu gà lá é", "/images/menu/lau-ga-la-e.jpg");
        map.put("Tôm sú nướng muối ớt", "/images/menu/tom-su-nuong.jpg");
        map.put("Cua rang me", "/images/menu/cua-rang-me.jpg");
        map.put("Mực hấp gừng", "/images/menu/muc-hap-gung.jpg");
        map.put("Chè khúc bạch", "/images/menu/che-khuc-bach.jpg");
        map.put("Bánh flan caramel", "/images/menu/banh-flan.jpg");
        map.put("Trái cây theo mùa", "/images/menu/trai-cay.jpg");
        map.put("Trà sen", "/images/menu/tra-sen.jpg");
        map.put("Nước ép cam", "/images/menu/nuoc-ep-cam.jpg");
        map.put("Cà phê sữa đá", "/images/menu/ca-phe-sua-da.jpg");
        map.put("Bia Sài Gòn", "/images/menu/bia-sai-gon.jpg");
        map.put("Sinh tố bơ", "/images/menu/sinh-to-bo.jpg");
        return map;
    }

    public List<MenuItem> seedMenuItems() {
        record M(String name, String cat, long price, String icon, String imageUrl, String desc, String status) {}
        List<M> defs = List.of(
                new M("Gỏi cuốn tôm thịt", "Khai vị", 65000, "🥢", "/images/menu/goi-cuon.jpg", "Bánh tráng cuốn tôm, thịt ba chỉ, bún, rau thơm, chấm tương đậu phộng.", "AVAILABLE"),
                new M("Chả giò rế", "Khai vị", 75000, "🥟", "/images/menu/cha-gio.jpg", "Chả giò rế giòn rụm nhân tôm thịt, ăn kèm rau sống.", "AVAILABLE"),
                new M("Gỏi ngó sen tôm thịt", "Khai vị", 95000, "🥗", "/images/menu/goi-ngo-sen.jpg", "Ngó sen giòn trộn tôm, thịt, rau răm và nước mắm chua ngọt.", "AVAILABLE"),
                new M("Súp cua trứng bắc thảo", "Khai vị", 55000, "🍲", "/images/menu/sup-cua.jpg", "Súp cua thanh ngọt, trứng bắc thảo, nấm tuyết.", "AVAILABLE"),
                new M("Phở bò đặc biệt", "Món chính", 85000, "🍜", "/images/menu/pho-bo.jpg", "Nước dùng hầm xương 12 tiếng, tái, nạm, gầu, bò viên.", "AVAILABLE"),
                new M("Bún chả Hà Nội", "Món chính", 75000, "🍜", "/images/menu/bun-cha.jpg", "Chả nướng than hoa, nước chấm chua ngọt, bún tươi.", "AVAILABLE"),
                new M("Cơm tấm sườn bì chả", "Món chính", 70000, "🍚", "/images/menu/com-tam.jpg", "Sườn nướng mật ong, bì, chả trứng, mỡ hành.", "AVAILABLE"),
                new M("Cá kho tộ", "Món chính", 145000, "🐟", "/images/menu/ca-kho-to.jpg", "Cá basa kho tộ đất, tiêu xanh, ăn kèm cơm trắng.", "AVAILABLE"),
                new M("Bò lúc lắc", "Món chính", 165000, "🥩", "/images/menu/bo-luc-lac.jpg", "Thăn bò Úc xào lửa lớn, khoai tây chiên, salad.", "AVAILABLE"),
                new M("Gà nướng lá chanh", "Món chính", 185000, "🍗", "/images/menu/ga-nuong.jpg", "Nửa con gà ta nướng lá chanh, muối ớt xanh.", "AVAILABLE"),
                new M("Lẩu Thái hải sản", "Lẩu", 359000, "🍲", "/images/menu/lau-thai.jpg", "Tôm, mực, nghêu, cá, nước lẩu chua cay. Dành cho 3–4 người.", "AVAILABLE"),
                new M("Lẩu mắm miền Tây", "Lẩu", 329000, "🥘", "/images/menu/lau-mam.jpg", "Mắm cá linh, cá lóc, tôm, thịt ba chỉ, rau đồng.", "AVAILABLE"),
                new M("Lẩu gà lá é", "Lẩu", 299000, "🍲", "/images/menu/lau-ga-la-e.jpg", "Gà ta, lá é Phú Yên, măng chua.", "UNAVAILABLE"),
                new M("Tôm sú nướng muối ớt", "Hải sản", 245000, "🦐", "/images/menu/tom-su-nuong.jpg", "500g tôm sú nướng muối ớt thơm cay.", "AVAILABLE"),
                new M("Cua rang me", "Hải sản", 395000, "🦀", "/images/menu/cua-rang-me.jpg", "Cua thịt Cà Mau rang sốt me chua ngọt.", "AVAILABLE"),
                new M("Mực hấp gừng", "Hải sản", 175000, "🦑", "/images/menu/muc-hap-gung.jpg", "Mực ống tươi hấp gừng sả.", "AVAILABLE"),
                new M("Chè khúc bạch", "Tráng miệng", 45000, "🍮", "/images/menu/che-khuc-bach.jpg", "Khúc bạch hạnh nhân, nhãn, hạt é.", "AVAILABLE"),
                new M("Bánh flan caramel", "Tráng miệng", 35000, "🍮", "/images/menu/banh-flan.jpg", "Flan trứng sữa mềm mịn, caramel đắng nhẹ.", "AVAILABLE"),
                new M("Trái cây theo mùa", "Tráng miệng", 65000, "🍉", "/images/menu/trai-cay.jpg", "Đĩa trái cây tươi theo mùa.", "AVAILABLE"),
                new M("Trà sen", "Đồ uống", 25000, "🍵", "/images/menu/tra-sen.jpg", "Trà ướp sen Tây Hồ.", "AVAILABLE"),
                new M("Nước ép cam", "Đồ uống", 45000, "🍊", "/images/menu/nuoc-ep-cam.jpg", "Cam sành vắt tươi.", "AVAILABLE"),
                new M("Cà phê sữa đá", "Đồ uống", 35000, "☕", "/images/menu/ca-phe-sua-da.jpg", "Cà phê phin truyền thống.", "AVAILABLE"),
                new M("Bia Sài Gòn", "Đồ uống", 30000, "🍺", "/images/menu/bia-sai-gon.jpg", "Chai 330ml.", "AVAILABLE"),
                new M("Sinh tố bơ", "Đồ uống", 50000, "🥑", "/images/menu/sinh-to-bo.jpg", "Bơ sáp Đắk Lắk xay cùng sữa đặc.", "AVAILABLE")
        );
        List<MenuItem> out = new ArrayList<>();
        for (M d : defs) {
            MenuItem item = new MenuItem();
            item.setName(d.name());
            item.setCategory(d.cat());
            item.setPrice(BigDecimal.valueOf(d.price()));
            item.setIcon(d.icon());
            item.setImageUrl(d.imageUrl());
            item.setDescription(d.desc());
            item.setStatus(d.status());
            out.add(menuItemRepository.save(item));
        }
        return out;
    }
}
