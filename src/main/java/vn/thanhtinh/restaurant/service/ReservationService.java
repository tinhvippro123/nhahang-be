package vn.thanhtinh.restaurant.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.dto.ReservationDtos.*;
import vn.thanhtinh.restaurant.dto.TableDtos.TableOptionDto;
import vn.thanhtinh.restaurant.entity.DiningTable;
import vn.thanhtinh.restaurant.entity.Order;
import vn.thanhtinh.restaurant.entity.Reservation;
import vn.thanhtinh.restaurant.entity.ReservationHistory;
import vn.thanhtinh.restaurant.exception.ConflictException;
import vn.thanhtinh.restaurant.exception.NotFoundException;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.DiningTableRepository;
import vn.thanhtinh.restaurant.repository.OrderRepository;
import vn.thanhtinh.restaurant.repository.ReservationHistoryRepository;
import vn.thanhtinh.restaurant.repository.ReservationRepository;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReservationService {

    private static final List<String> ALL_STATUSES = List.of(
            "PENDING", "CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED", "EXPIRED"
    );

    private final DiningTableRepository tableRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationHistoryRepository historyRepository;
    private final OrderRepository orderRepository;
    private final SecureRandom random = new SecureRandom();

    public ReservationService(
            DiningTableRepository tableRepository,
            ReservationRepository reservationRepository,
            ReservationHistoryRepository historyRepository,
            OrderRepository orderRepository
    ) {
        this.tableRepository = tableRepository;
        this.reservationRepository = reservationRepository;
        this.historyRepository = historyRepository;
        this.orderRepository = orderRepository;
    }

    /**
     * Tự động chuyển các đặt bàn quá giờ hẹn + 30 phút sang EXPIRED để giải phóng bàn (J.10).
     */
    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void expireStaleReservations() {
        Instant cutoff = Instant.now().minus(BusinessRules.GRACE_MINUTES, ChronoUnit.MINUTES);
        List<Reservation> stale = reservationRepository.findStaleBefore(cutoff);
        if (stale.isEmpty()) return;
        Instant now = Instant.now();
        for (Reservation r : stale) {
            r.setStatus("EXPIRED");
            r.setUpdatedAt(now);
            reservationRepository.save(r);
            recordHistory(r.getId(), "EXPIRED", now, "Hệ thống", "Quá giờ hẹn, khách không đến");
        }
    }

    // ---- Khách hàng & Tra cứu (J.2, J.6, J.11) ----

    @Transactional
    public AvailabilityResponse searchAvailability(String dateStr, String timeStr, Integer partySize, boolean staff) {
        expireStaleReservations();
        Slot slot = validateSlot(dateStr, timeStr, partySize, staff);
        Instant now = Instant.now();

        List<TableOptionDto> tables = tableRepository.findAll().stream()
                .filter(t -> isTableFree(t, slot.start(), slot.end(), slot.partySize(), now))
                .sorted(Comparator.comparingInt(DiningTable::getCapacity).thenComparing(DiningTable::getCode))
                .map(t -> new TableOptionDto(t.getId(), t.getCode(), t.getArea(), t.getCapacity(), t.getNote()))
                .toList();

        return new AvailabilityResponse(slot.start(), slot.end(), slot.partySize(), tables, now);
    }

    /**
     * Tạo đặt bàn mới. Khóa bi quan hàng dining_tables (SELECT ... FOR UPDATE) trước khi
     * kiểm tra lại overlap và ghi DB để chống hai request đồng thời đặt trùng bàn (J.6).
     */
    @Transactional
    public PublicReservationDto create(CreateReservationRequest req, boolean staff, String actorName) {
        expireStaleReservations();
        if (req.tableId() == null) {
            throw new ValidationException("Vui lòng chọn bàn.");
        }
        if (req.startTime() == null) {
            throw new ValidationException("Thời gian đặt bàn không hợp lệ.");
        }
        ZonedDateTime startZdt = req.startTime().atZone(BusinessRules.ZONE);
        Slot slot = validateSlot(
                startZdt.toLocalDate().toString(),
                String.format("%02d:%02d", startZdt.getHour(), startZdt.getMinute()),
                req.partySize(),
                staff
        );

        String customerName = req.customerName() == null ? "" : req.customerName().trim();
        String phone = BusinessRules.normalizePhone(req.phone());
        String email = req.email() == null ? "" : req.email().trim();
        String note = req.note() == null ? "" : req.note().trim();

        Map<String, String> errors = new LinkedHashMap<>();
        if (customerName.length() < 2 || customerName.length() > 60) {
            errors.put("customerName", "Họ tên từ 2 đến 60 ký tự.");
        }
        if (!BusinessRules.PHONE_PATTERN.matcher(phone).matches()) {
            errors.put("phone", "Số điện thoại không hợp lệ.");
        }
        if (!email.isEmpty() && !BusinessRules.EMAIL_PATTERN.matcher(email).matches()) {
            errors.put("email", "Email không hợp lệ.");
        }
        if (note.length() > 200) {
            errors.put("note", "Ghi chú tối đa 200 ký tự.");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("Thông tin đặt bàn chưa hợp lệ.", errors);
        }

        // Khóa bi quan dòng bàn trong transaction (SELECT ... FOR UPDATE)
        DiningTable table = tableRepository.findByIdForUpdate(req.tableId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn."));

        if (!isTableFree(table, slot.start(), slot.end(), slot.partySize(), Instant.now())) {
            throw new ConflictException("Rất tiếc, bàn " + table.getCode()
                    + " vừa được đặt hoặc không còn phù hợp cho khung giờ này. Vui lòng chọn bàn khác.");
        }

        Instant now = Instant.now();
        Reservation r = new Reservation();
        r.setCode(generateUniqueCode());
        r.setTableId(table.getId());
        r.setPartySize(slot.partySize());
        r.setStartTime(slot.start());
        r.setEndTime(slot.end());
        r.setCustomerName(customerName);
        r.setPhone(phone);
        r.setEmail(email);
        r.setNote(note);
        r.setSource(staff ? "PHONE" : "ONLINE");
        r.setStatus(staff ? "CONFIRMED" : "PENDING");
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        r = reservationRepository.save(r);

        if (staff) {
            recordHistory(r.getId(), "PENDING", now, actorName, "");
            recordHistory(r.getId(), "CONFIRMED", now, actorName, "Nhân viên tạo qua điện thoại");
        } else {
            recordHistory(r.getId(), "PENDING", now, "Khách hàng", "");
        }

        return toPublicView(r, table);
    }

    @Transactional
    public PublicReservationDto lookup(String code, String phone) {
        expireStaleReservations();
        String c = BusinessRules.normalizeCode(code);
        String p = BusinessRules.normalizePhone(phone);
        Reservation r = reservationRepository.findByCodeAndPhone(c, p)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đặt bàn khớp với mã và số điện thoại đã nhập."));
        DiningTable table = tableRepository.findById(r.getTableId()).orElse(null);
        return toPublicView(r, table);
    }

    @Transactional
    public PublicReservationDto cancelByCustomer(String code, String phone) {
        expireStaleReservations();
        String c = BusinessRules.normalizeCode(code);
        String p = BusinessRules.normalizePhone(phone);
        Reservation r = reservationRepository.findByCodeAndPhoneForUpdate(c, p)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đặt bàn khớp với mã và số điện thoại đã nhập."));
        requireTransition(r, List.of("PENDING", "CONFIRMED"), "hủy");
        if (!r.getStartTime().isAfter(Instant.now())) {
            throw new ConflictException("Đã đến giờ hẹn, vui lòng liên hệ nhà hàng để được hỗ trợ.");
        }
        Instant now = Instant.now();
        r.setStatus("CANCELLED");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        recordHistory(r.getId(), "CANCELLED", now, "Khách hàng", "Khách tự hủy trực tuyến");

        DiningTable table = tableRepository.findById(r.getTableId()).orElse(null);
        return toPublicView(r, table);
    }

    // ---- Nhân viên / Quản lý (J.9, J.4, J.10) ----

    @Transactional
    public ReservationListResponse list(String dateStr, String status, String keyword) {
        expireStaleReservations();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        List<Reservation> all;
        if (dateStr != null && !dateStr.isBlank()) {
            LocalDate date;
            try {
                date = LocalDate.parse(dateStr.trim());
            } catch (DateTimeParseException ex) {
                throw new ValidationException("Ngày lọc không hợp lệ.");
            }
            Instant dayStart = date.atStartOfDay(BusinessRules.ZONE).toInstant();
            Instant dayEnd = date.plusDays(1).atStartOfDay(BusinessRules.ZONE).toInstant();
            all = reservationRepository.findByStartTimeBetween(dayStart, dayEnd);
        } else {
            all = reservationRepository.findAllOrderByStartTimeAsc();
        }

        List<Reservation> base = all.stream()
                .filter(r -> kw.isEmpty()
                        || r.getCode().toLowerCase(Locale.ROOT).contains(kw)
                        || r.getCustomerName().toLowerCase(Locale.ROOT).contains(kw)
                        || r.getPhone().contains(kw))
                .toList();

        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("ALL", (long) base.size());
        for (String st : ALL_STATUSES) {
            counts.put(st, base.stream().filter(r -> st.equals(r.getStatus())).count());
        }

        List<Reservation> filtered = base.stream()
                .filter(r -> status == null || status.isBlank() || status.equals(r.getStatus()))
                .toList();

        if (filtered.isEmpty()) {
            return new ReservationListResponse(List.of(), counts);
        }

        Map<Long, DiningTable> tableMap = tableRepository.findAll().stream()
                .collect(Collectors.toMap(DiningTable::getId, Function.identity()));
        List<Long> ids = filtered.stream().map(Reservation::getId).toList();
        Map<Long, List<ReservationHistory>> historyMap = historyRepository
                .findByReservationIdInOrderByChangedAtAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(ReservationHistory::getReservationId));
        Map<Long, Long> orderMap = orderRepository.findByReservationIdIn(ids).stream()
                .collect(Collectors.toMap(Order::getReservationId, Order::getId, (a, b) -> a));

        List<AdminReservationDto> items = filtered.stream()
                .map(r -> toAdminView(
                        r,
                        tableMap.get(r.getTableId()),
                        historyMap.getOrDefault(r.getId(), List.of()),
                        orderMap.get(r.getId())
                ))
                .toList();

        return new ReservationListResponse(items, counts);
    }

    @Transactional
    public AdminReservationDto confirm(Long id, String actorName) {
        expireStaleReservations();
        Reservation r = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đặt bàn."));
        requireTransition(r, List.of("PENDING"), "xác nhận");
        Instant now = Instant.now();
        r.setStatus("CONFIRMED");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        recordHistory(r.getId(), "CONFIRMED", now, actorName, "");
        return loadAdminView(r);
    }

    @Transactional
    public AdminReservationDto checkIn(Long id, String actorName) {
        expireStaleReservations();
        Reservation r = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đặt bàn."));
        requireTransition(r, List.of("CONFIRMED"), "nhận bàn");

        LocalDate today = LocalDate.now(BusinessRules.ZONE);
        LocalDate resDate = r.getStartTime().atZone(BusinessRules.ZONE).toLocalDate();
        if (!resDate.equals(today)) {
            throw new ValidationException("Chỉ nhận bàn cho đặt bàn của ngày hôm nay.");
        }

        // Khóa bàn trước khi kiểm tra & mở đơn
        tableRepository.findByIdForUpdate(r.getTableId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn."));

        if (orderRepository.existsByTableIdAndStatusIn(r.getTableId(), BusinessRules.ACTIVE_ORDER_STATUSES)) {
            throw new ConflictException("Bàn đang có khách khác chưa thanh toán. Hãy hoàn tất bàn trước.");
        }

        Instant now = Instant.now();
        r.setStatus("CHECKED_IN");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        recordHistory(r.getId(), "CHECKED_IN", now, actorName, "");

        Order order = new Order();
        order.setTableId(r.getTableId());
        order.setReservationId(r.getId());
        order.setGuests(r.getPartySize());
        order.setStatus("OPEN");
        order.setOpenedAt(now);
        order.setCreatedBy(actorName);
        orderRepository.save(order);

        return loadAdminView(r);
    }

    @Transactional
    public AdminReservationDto cancel(Long id, String reason, String actorName) {
        expireStaleReservations();
        Reservation r = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đặt bàn."));
        requireTransition(r, List.of("PENDING", "CONFIRMED"), "hủy");
        String note = reason == null ? "" : reason.trim();
        if (note.length() > 200) note = note.substring(0, 200);
        Instant now = Instant.now();
        r.setStatus("CANCELLED");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        recordHistory(r.getId(), "CANCELLED", now, actorName, note);
        return loadAdminView(r);
    }

    @Transactional
    public AdminReservationDto markNoShow(Long id, String actorName) {
        Reservation r = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đặt bàn."));
        requireTransition(r, List.of("PENDING", "CONFIRMED"), "đánh dấu không đến");
        if (r.getStartTime().isAfter(Instant.now())) {
            throw new ValidationException("Chưa đến giờ hẹn, chưa thể đánh dấu khách không đến.");
        }
        Instant now = Instant.now();
        r.setStatus("EXPIRED");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        recordHistory(r.getId(), "EXPIRED", now, actorName, "Khách không đến");
        return loadAdminView(r);
    }

    // ---- Helpers ----

    private boolean isTableFree(DiningTable table, Instant start, Instant end, int partySize, Instant now) {
        if (!"ACTIVE".equals(table.getStatus()) || table.getCapacity() < partySize) {
            return false;
        }
        boolean hasActiveOrder = orderRepository.existsByTableIdAndStatusIn(table.getId(), BusinessRules.ACTIVE_ORDER_STATUSES);
        if (hasActiveOrder && start.isBefore(now.plus(BusinessRules.DURATION_MINUTES, ChronoUnit.MINUTES))) {
            return false;
        }
        return !reservationRepository.existsOverlapping(
                table.getId(), start, end, BusinessRules.OCCUPYING_RESERVATION_STATUSES);
    }

    private Slot validateSlot(String dateStr, String timeStr, Integer partySize, boolean staff) {
        LocalDate date;
        try {
            date = LocalDate.parse(dateStr == null ? "" : dateStr.trim());
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Ngày đến không hợp lệ.");
        }

        LocalTime time;
        try {
            time = LocalTime.parse(timeStr == null ? "" : timeStr.trim());
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Giờ đến phải trong khung 10:00–20:00.");
        }
        int minuteOfDay = time.getHour() * 60 + time.getMinute();
        int openMin = BusinessRules.OPEN_TIME.getHour() * 60 + BusinessRules.OPEN_TIME.getMinute();
        int closeMin = BusinessRules.LAST_START_TIME.getHour() * 60 + BusinessRules.LAST_START_TIME.getMinute();
        if (minuteOfDay < openMin || minuteOfDay > closeMin || (minuteOfDay - openMin) % BusinessRules.SLOT_STEP_MINUTES != 0) {
            throw new ValidationException("Giờ đến phải trong khung 10:00–20:00.");
        }

        if (partySize == null || partySize < 1 || partySize > BusinessRules.MAX_PARTY_SIZE) {
            throw new ValidationException("Số khách từ 1 đến " + BusinessRules.MAX_PARTY_SIZE + ".");
        }

        Instant start = ZonedDateTime.of(date, time, BusinessRules.ZONE).toInstant();
        long leadMinutes = staff ? 0L : BusinessRules.MIN_LEAD_MINUTES;
        if (start.isBefore(Instant.now().plus(leadMinutes, ChronoUnit.MINUTES))) {
            throw new ValidationException(staff
                    ? "Không thể đặt bàn cho thời điểm đã qua."
                    : "Vui lòng chọn giờ đến cách hiện tại ít nhất " + BusinessRules.MIN_LEAD_MINUTES + " phút.");
        }

        LocalDate maxDate = LocalDate.now(BusinessRules.ZONE).plusDays(BusinessRules.MAX_DAYS_AHEAD);
        if (date.isAfter(maxDate)) {
            throw new ValidationException("Chỉ nhận đặt bàn trước tối đa " + BusinessRules.MAX_DAYS_AHEAD + " ngày.");
        }
        return new Slot(start, start.plus(BusinessRules.DURATION_MINUTES, ChronoUnit.MINUTES), partySize);
    }

    private void requireTransition(Reservation r, List<String> allowed, String action) {
        if (!allowed.contains(r.getStatus())) {
            throw new ConflictException("Đặt bàn " + r.getCode() + " đang ở trạng thái \""
                    + BusinessRules.reservationStatusLabel(r.getStatus())
                    + "\", không thể " + action + ". Dữ liệu đã được làm mới.");
        }
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("TT");
            for (int i = 0; i < 6; i++) {
                sb.append(BusinessRules.CODE_CHARS.charAt(random.nextInt(BusinessRules.CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!reservationRepository.existsByCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Không thể sinh mã đặt bàn duy nhất.");
    }

    private void recordHistory(Long reservationId, String status, Instant at, String actor, String note) {
        ReservationHistory h = new ReservationHistory();
        h.setReservationId(reservationId);
        h.setStatus(status);
        h.setChangedAt(at);
        h.setActor(actor);
        h.setNote(note == null ? "" : note);
        historyRepository.save(h);
    }

    private PublicReservationDto toPublicView(Reservation r, DiningTable table) {
        List<PublicHistoryDto> hist = historyRepository
                .findByReservationIdOrderByChangedAtAscIdAsc(r.getId()).stream()
                .map(h -> new PublicHistoryDto(h.getStatus(), h.getChangedAt()))
                .toList();
        boolean canCancel = ("PENDING".equals(r.getStatus()) || "CONFIRMED".equals(r.getStatus()))
                && r.getStartTime().isAfter(Instant.now());
        return new PublicReservationDto(
                r.getCode(),
                r.getStatus(),
                r.getCustomerName(),
                r.getPhone(),
                r.getPartySize(),
                r.getStartTime(),
                r.getEndTime(),
                table != null ? table.getCode() : null,
                table != null ? table.getArea() : null,
                r.getNote(),
                r.getCreatedAt(),
                canCancel,
                hist
        );
    }

    private AdminReservationDto loadAdminView(Reservation r) {
        DiningTable table = tableRepository.findById(r.getTableId()).orElse(null);
        List<ReservationHistory> histories = historyRepository.findByReservationIdOrderByChangedAtAscIdAsc(r.getId());
        Long orderId = orderRepository.findByReservationId(r.getId()).map(Order::getId).orElse(null);
        return toAdminView(r, table, histories, orderId);
    }

    private AdminReservationDto toAdminView(Reservation r, DiningTable table, List<ReservationHistory> histories, Long orderId) {
        List<AdminHistoryDto> histDtos = histories.stream()
                .map(h -> new AdminHistoryDto(h.getStatus(), h.getChangedAt(), h.getActor(), h.getNote()))
                .toList();
        return new AdminReservationDto(
                r.getId(),
                r.getCode(),
                r.getTableId(),
                r.getPartySize(),
                r.getStartTime(),
                r.getEndTime(),
                r.getCustomerName(),
                r.getPhone(),
                r.getEmail(),
                r.getNote(),
                r.getStatus(),
                r.getSource(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                histDtos,
                table != null ? table.getCode() : null,
                table != null ? table.getArea() : null,
                table != null ? table.getCapacity() : null,
                orderId
        );
    }

    private record Slot(Instant start, Instant end, int partySize) {}
}
