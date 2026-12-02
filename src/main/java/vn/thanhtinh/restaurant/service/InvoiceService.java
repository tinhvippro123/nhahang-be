package vn.thanhtinh.restaurant.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.dto.InvoiceDtos.InvoiceViewDto;
import vn.thanhtinh.restaurant.dto.InvoiceDtos.PayInvoiceRequest;
import vn.thanhtinh.restaurant.entity.*;
import vn.thanhtinh.restaurant.exception.ConflictException;
import vn.thanhtinh.restaurant.exception.NotFoundException;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final DiningTableRepository tableRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationHistoryRepository historyRepository;
    private final PaymentLogRepository paymentLogRepository;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            DiningTableRepository tableRepository,
            ReservationRepository reservationRepository,
            ReservationHistoryRepository historyRepository,
            PaymentLogRepository paymentLogRepository
    ) {
        this.invoiceRepository = invoiceRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.tableRepository = tableRepository;
        this.reservationRepository = reservationRepository;
        this.historyRepository = historyRepository;
        this.paymentLogRepository = paymentLogRepository;
    }

    /**
     * Lập hóa đơn từ đơn món (K.5). Tổng tiền luôn tính lại phía server từ order_items.
     * Nếu đơn đã có hóa đơn, trả về hóa đơn hiện có (không lập lặp).
     */
    @Transactional
    public InvoiceViewDto createFromOrder(Long orderId, String actorName) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn món."));

        Optional<Invoice> existing = invoiceRepository.findByOrderId(orderId);
        if (existing.isPresent()) {
            return buildView(existing.get());
        }
        if (!"OPEN".equals(order.getStatus())) {
            throw new ConflictException("Đơn không còn ở trạng thái phục vụ.");
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(orderId);
        if (items.isEmpty()) {
            throw new ValidationException("Đơn chưa có món nào.");
        }

        OrderService.Totals totals = OrderService.computeTotals(items);
        Instant now = Instant.now();

        Invoice inv = new Invoice();
        inv.setCode("TMP-" + UUID.randomUUID().toString().substring(0, 8));
        inv.setOrderId(order.getId());
        inv.setTableId(order.getTableId());
        inv.setSubtotal(BigDecimal.valueOf(totals.subtotal()));
        inv.setVatRate(totals.vatRate());
        inv.setVatAmount(BigDecimal.valueOf(totals.vatAmount()));
        inv.setTotal(BigDecimal.valueOf(totals.total()));
        inv.setStatus("UNPAID");
        inv.setCreatedAt(now);
        inv.setCreatedBy(actorName);
        inv = invoiceRepository.saveAndFlush(inv);

        inv.setCode(String.format("HD%05d", inv.getId()));
        inv = invoiceRepository.save(inv);

        order.setStatus("INVOICED");
        orderRepository.save(order);

        return buildView(inv);
    }

    @Transactional(readOnly = true)
    public List<InvoiceViewDto> list(String status, String fromStr, String toStr, String keyword) {
        LocalDate fromDate = parseDate(fromStr);
        LocalDate toDate = parseDate(toStr);
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        List<Invoice> invoices = invoiceRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(i -> status == null || status.isBlank() || status.equals(i.getStatus()))
                .filter(i -> {
                    LocalDate createdDate = i.getCreatedAt().atZone(BusinessRules.ZONE).toLocalDate();
                    if (fromDate != null && createdDate.isBefore(fromDate)) return false;
                    if (toDate != null && createdDate.isAfter(toDate)) return false;
                    return true;
                })
                .toList();

        if (invoices.isEmpty()) return List.of();

        Map<Long, DiningTable> tableMap = tableRepository.findAll().stream()
                .collect(Collectors.toMap(DiningTable::getId, Function.identity()));
        List<Long> orderIds = invoices.stream().map(Invoice::getOrderId).toList();
        Map<Long, Order> orderMap = orderRepository.findAllById(orderIds).stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        Map<Long, List<OrderItem>> itemsMap = orderItemRepository.findByOrderIdInOrderByIdAsc(orderIds).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));

        List<Long> resIds = orderMap.values().stream()
                .map(Order::getReservationId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, Reservation> resMap = resIds.isEmpty()
                ? Map.of()
                : reservationRepository.findAllById(resIds).stream()
                        .collect(Collectors.toMap(Reservation::getId, Function.identity()));

        return invoices.stream()
                .map(inv -> {
                    Order o = orderMap.get(inv.getOrderId());
                    Reservation r = (o != null && o.getReservationId() != null) ? resMap.get(o.getReservationId()) : null;
                    return toView(inv, tableMap.get(inv.getTableId()), o, r, itemsMap.getOrDefault(inv.getOrderId(), List.of()));
                })
                .filter(v -> kw.isEmpty()
                        || v.code().toLowerCase(Locale.ROOT).contains(kw)
                        || (v.tableCode() != null && v.tableCode().toLowerCase(Locale.ROOT).contains(kw))
                        || v.customerName().toLowerCase(Locale.ROOT).contains(kw))
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceViewDto get(Long id) {
        Invoice inv = invoiceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hóa đơn."));
        return buildView(inv);
    }

    /**
     * Xác nhận thanh toán nội bộ, khóa hóa đơn FOR UPDATE và hỗ trợ idempotencyKey (K.3).
     */
    @Transactional
    public InvoiceViewDto pay(Long id, PayInvoiceRequest req, String actorName) {
        Invoice inv = invoiceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hóa đơn."));

        String key = (req.idempotencyKey() == null || req.idempotencyKey().isBlank())
                ? null
                : req.idempotencyKey().trim();

        if ("PAID".equals(inv.getStatus())) {
            if (key != null && key.equals(inv.getIdempotencyKey())) {
                return buildView(inv);
            }
            throw new ConflictException("Hóa đơn " + inv.getCode() + " đã được thanh toán trước đó, không ghi nhận lặp.");
        }

        if (req.method() == null || !BusinessRules.PAYMENT_METHODS.contains(req.method())) {
            throw new ValidationException("Phương thức thanh toán không hợp lệ.");
        }

        long totalVal = inv.getTotal().longValueExact();
        long received = "CASH".equals(req.method())
                ? (req.receivedAmount() == null ? -1L : req.receivedAmount())
                : totalVal;
        if (received < totalVal) {
            throw new ValidationException("Số tiền khách đưa chưa đủ.");
        }

        Instant now = Instant.now();
        inv.setStatus("PAID");
        inv.setPaymentMethod(req.method());
        inv.setReceivedAmount(BigDecimal.valueOf(received));
        inv.setChangeAmount(BigDecimal.valueOf(received - totalVal));
        inv.setPaidAt(now);
        inv.setPaidBy(actorName);
        inv.setIdempotencyKey(key);
        inv = invoiceRepository.save(inv);

        PaymentLog log = new PaymentLog();
        log.setInvoiceId(inv.getId());
        log.setAmount(inv.getTotal());
        log.setMethod(req.method());
        log.setPaidAt(now);
        log.setPaidBy(actorName);
        log.setIdempotencyKey(key);
        paymentLogRepository.save(log);

        final String invoiceCode = inv.getCode();
        Order order = orderRepository.findByIdForUpdate(inv.getOrderId()).orElse(null);
        if (order != null) {
            order.setStatus("PAID");
            orderRepository.save(order);
            if (order.getReservationId() != null) {
                reservationRepository.findByIdForUpdate(order.getReservationId()).ifPresent(r -> {
                    if ("CHECKED_IN".equals(r.getStatus())) {
                        r.setStatus("COMPLETED");
                        r.setUpdatedAt(now);
                        reservationRepository.save(r);
                        ReservationHistory h = new ReservationHistory();
                        h.setReservationId(r.getId());
                        h.setStatus("COMPLETED");
                        h.setChangedAt(now);
                        h.setActor(actorName);
                        h.setNote("Thanh toán " + invoiceCode);
                        historyRepository.save(h);
                    }
                });
            }
        }

        return buildView(inv);
    }

    private InvoiceViewDto buildView(Invoice inv) {
        DiningTable table = tableRepository.findById(inv.getTableId()).orElse(null);
        Order order = orderRepository.findById(inv.getOrderId()).orElse(null);
        Reservation res = (order != null && order.getReservationId() != null)
                ? reservationRepository.findById(order.getReservationId()).orElse(null)
                : null;
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(inv.getOrderId());
        return toView(inv, table, order, res, items);
    }

    private static InvoiceViewDto toView(Invoice inv, DiningTable table, Order order, Reservation res, List<OrderItem> items) {
        int count = items.stream().mapToInt(OrderItem::getQuantity).sum();
        return new InvoiceViewDto(
                inv.getId(),
                inv.getCode(),
                inv.getOrderId(),
                inv.getTableId(),
                OrderService.toItemDtos(items),
                inv.getSubtotal().longValueExact(),
                inv.getVatRate(),
                inv.getVatAmount().longValueExact(),
                inv.getTotal().longValueExact(),
                inv.getStatus(),
                inv.getPaymentMethod(),
                inv.getReceivedAmount() != null ? inv.getReceivedAmount().longValueExact() : null,
                inv.getChangeAmount() != null ? inv.getChangeAmount().longValueExact() : null,
                inv.getCreatedAt(),
                inv.getPaidAt(),
                inv.getCreatedBy(),
                inv.getPaidBy(),
                inv.getIdempotencyKey(),
                table != null ? table.getCode() : null,
                table != null ? table.getArea() : null,
                order != null ? order.getGuests() : null,
                order != null ? order.getOpenedAt() : null,
                res != null ? res.getCode() : null,
                res != null ? res.getCustomerName() : "Khách vãng lai",
                count
        );
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Ngày lọc không hợp lệ.");
        }
    }
}
