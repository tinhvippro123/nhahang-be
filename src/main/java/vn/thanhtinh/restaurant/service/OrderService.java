package vn.thanhtinh.restaurant.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.dto.OrderDtos.*;
import vn.thanhtinh.restaurant.entity.*;
import vn.thanhtinh.restaurant.exception.ConflictException;
import vn.thanhtinh.restaurant.exception.NotFoundException;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private final DiningTableRepository tableRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MenuItemRepository menuItemRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationHistoryRepository historyRepository;
    private final InvoiceRepository invoiceRepository;

    public OrderService(
            DiningTableRepository tableRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            MenuItemRepository menuItemRepository,
            ReservationRepository reservationRepository,
            ReservationHistoryRepository historyRepository,
            InvoiceRepository invoiceRepository
    ) {
        this.tableRepository = tableRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.menuItemRepository = menuItemRepository;
        this.reservationRepository = reservationRepository;
        this.historyRepository = historyRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional(readOnly = true)
    public List<FloorTableDto> getFloor() {
        Instant now = Instant.now();
        Instant soon = now.plus(BusinessRules.UPCOMING_WINDOW_MINUTES, ChronoUnit.MINUTES);
        LocalDate today = LocalDate.now(BusinessRules.ZONE);
        Instant dayStart = today.atStartOfDay(BusinessRules.ZONE).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(BusinessRules.ZONE).toInstant();

        List<DiningTable> tables = tableRepository.findAllByOrderByCodeAsc();
        List<Order> activeOrders = orderRepository.findByStatusIn(BusinessRules.ACTIVE_ORDER_STATUSES);
        Map<Long, Order> orderByTable = activeOrders.stream()
                .collect(Collectors.toMap(Order::getTableId, Function.identity(), (a, b) -> a));

        Map<Long, List<OrderItem>> itemsByOrder = activeOrders.isEmpty()
                ? Map.of()
                : orderItemRepository.findByOrderIdInOrderByIdAsc(activeOrders.stream().map(Order::getId).toList())
                        .stream().collect(Collectors.groupingBy(OrderItem::getOrderId));

        Map<Long, Reservation> nextResByTable = reservationRepository.findByStartTimeBetween(dayStart, dayEnd).stream()
                .filter(r -> "PENDING".equals(r.getStatus()) || "CONFIRMED".equals(r.getStatus()))
                .collect(Collectors.toMap(
                        Reservation::getTableId,
                        Function.identity(),
                        (a, b) -> a.getStartTime().isBefore(b.getStartTime()) ? a : b
                ));

        return tables.stream().map(t -> {
            Order o = orderByTable.get(t.getId());
            Reservation next = nextResByTable.get(t.getId());
            String liveStatus = "AVAILABLE";
            if ("INACTIVE".equals(t.getStatus())) {
                liveStatus = "INACTIVE";
            } else if (o != null) {
                liveStatus = "OPEN".equals(o.getStatus()) ? "SERVING" : "BILLING";
            } else if (next != null && !next.getStartTime().isAfter(soon)) {
                liveStatus = "RESERVED";
            }

            FloorOrderSummaryDto orderSummary = null;
            if (o != null) {
                List<OrderItem> items = itemsByOrder.getOrDefault(o.getId(), List.of());
                Totals totals = computeTotals(items);
                int count = items.stream().mapToInt(OrderItem::getQuantity).sum();
                orderSummary = new FloorOrderSummaryDto(o.getId(), o.getStatus(), o.getGuests(), o.getOpenedAt(), totals.total(), count);
            }
            return new FloorTableDto(
                    t.getId(), t.getCode(), t.getArea(), t.getCapacity(),
                    t.getStatus(), liveStatus, orderSummary, toReservationSummary(next)
            );
        }).toList();
    }

    @Transactional(readOnly = true)
    public TableDetailDto getTableDetail(Long tableId) {
        DiningTable table = tableRepository.findById(tableId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn."));
        Order order = orderRepository.findFirstByTableIdAndStatusIn(tableId, BusinessRules.ACTIVE_ORDER_STATUSES)
                .orElse(null);
        Reservation next = findNextReservationToday(tableId);
        return new TableDetailDto(
                new TableSummaryDto(table.getId(), table.getCode(), table.getArea(), table.getCapacity(), table.getStatus(), table.getNote()),
                order != null ? toOrderView(order, table) : null,
                toReservationSummary(next)
        );
    }

    @Transactional
    public OrderViewDto openWalkIn(Long tableId, Integer guests, String actorName) {
        if (tableId == null) {
            throw new ValidationException("Vui lòng chọn bàn.");
        }
        DiningTable table = tableRepository.findByIdForUpdate(tableId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn."));
        if (!"ACTIVE".equals(table.getStatus())) {
            throw new ConflictException("Bàn " + table.getCode() + " đang ngừng hoạt động.");
        }
        if (orderRepository.existsByTableIdAndStatusIn(tableId, BusinessRules.ACTIVE_ORDER_STATUSES)) {
            throw new ConflictException("Bàn " + table.getCode() + " đã có khách. Dữ liệu đã được làm mới.");
        }
        if (guests == null || guests < 1 || guests > table.getCapacity()) {
            throw new ValidationException("Số khách từ 1 đến " + table.getCapacity() + ".");
        }

        Order order = new Order();
        order.setTableId(tableId);
        order.setReservationId(null);
        order.setGuests(guests);
        order.setStatus("OPEN");
        order.setOpenedAt(Instant.now());
        order.setCreatedBy(actorName);
        order = orderRepository.save(order);
        return toOrderView(order, table);
    }

    @Transactional
    public OrderViewDto addItem(Long orderId, Long menuItemId, Integer quantity) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn món."));
        requireOpen(order);

        if (menuItemId == null) {
            throw new ValidationException("Vui lòng chọn món.");
        }
        MenuItem menu = menuItemRepository.findById(menuItemId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món."));
        if (!"AVAILABLE".equals(menu.getStatus())) {
            throw new ConflictException("Món \"" + menu.getName() + "\" vừa ngừng bán. Thực đơn đã được làm mới.");
        }
        int qty = quantity == null ? 1 : quantity;
        if (qty < 1 || qty > 99) {
            throw new ValidationException("Số lượng từ 1 đến 99.");
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(orderId);
        // Chỉ gộp dòng nếu trùng cả món lẫn đơn giá snapshot tại thời điểm gọi (K.1)
        Optional<OrderItem> existing = items.stream()
                .filter(i -> i.getMenuItemId().equals(menu.getId())
                        && i.getUnitPriceSnapshot().compareTo(menu.getPrice()) == 0)
                .findFirst();

        if (existing.isPresent()) {
            OrderItem line = existing.get();
            line.setQuantity(Math.min(99, line.getQuantity() + qty));
            orderItemRepository.save(line);
        } else {
            OrderItem line = new OrderItem();
            line.setOrderId(orderId);
            line.setMenuItemId(menu.getId());
            line.setItemName(menu.getName());
            line.setItemIcon(menu.getIcon());
            line.setQuantity(qty);
            line.setUnitPriceSnapshot(menu.getPrice());
            orderItemRepository.save(line);
        }

        DiningTable table = tableRepository.findById(order.getTableId()).orElse(null);
        return toOrderView(order, table);
    }

    @Transactional
    public OrderViewDto updateItem(Long orderId, Long itemId, Integer quantity) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn món."));
        requireOpen(order);

        OrderItem line = orderItemRepository.findById(itemId)
                .filter(i -> i.getOrderId().equals(orderId))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy dòng món."));

        if (quantity == null || quantity < 0 || quantity > 99) {
            throw new ValidationException("Số lượng từ 0 đến 99.");
        }
        if (quantity == 0) {
            orderItemRepository.delete(line);
        } else {
            line.setQuantity(quantity);
            orderItemRepository.save(line);
        }

        DiningTable table = tableRepository.findById(order.getTableId()).orElse(null);
        return toOrderView(order, table);
    }

    @Transactional
    public void closeEmpty(Long orderId, String actorName) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn món."));
        requireOpen(order);

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(orderId);
        if (!items.isEmpty()) {
            throw new ValidationException("Đơn đã có món, hãy lập hóa đơn để thanh toán.");
        }
        order.setStatus("CANCELLED");
        orderRepository.save(order);

        if (order.getReservationId() != null) {
            reservationRepository.findByIdForUpdate(order.getReservationId()).ifPresent(r -> {
                if ("CHECKED_IN".equals(r.getStatus())) {
                    Instant now = Instant.now();
                    r.setStatus("COMPLETED");
                    r.setUpdatedAt(now);
                    reservationRepository.save(r);
                    ReservationHistory h = new ReservationHistory();
                    h.setReservationId(r.getId());
                    h.setStatus("COMPLETED");
                    h.setChangedAt(now);
                    h.setActor(actorName);
                    h.setNote("Đóng bàn, không gọi món");
                    historyRepository.save(h);
                }
            });
        }
    }

    public static Totals computeTotals(List<OrderItem> items) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItem i : items) {
            subtotal = subtotal.add(i.getUnitPriceSnapshot().multiply(BigDecimal.valueOf(i.getQuantity())));
        }
        BigDecimal vatAmount = subtotal.multiply(BusinessRules.VAT_RATE).setScale(0, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(vatAmount);
        return new Totals(subtotal.longValueExact(), BusinessRules.VAT_RATE, vatAmount.longValueExact(), total.longValueExact());
    }

    public static List<OrderItemDto> toItemDtos(List<OrderItem> items) {
        return items.stream()
                .map(i -> new OrderItemDto(
                        i.getId(),
                        i.getMenuItemId(),
                        i.getItemName(),
                        i.getItemIcon(),
                        i.getQuantity(),
                        i.getUnitPriceSnapshot().longValueExact()
                ))
                .toList();
    }

    private OrderViewDto toOrderView(Order order, DiningTable table) {
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByIdAsc(order.getId());
        Totals totals = computeTotals(items);
        int count = items.stream().mapToInt(OrderItem::getQuantity).sum();
        Long invoiceId = invoiceRepository.findByOrderId(order.getId()).map(Invoice::getId).orElse(null);
        Reservation res = order.getReservationId() != null
                ? reservationRepository.findById(order.getReservationId()).orElse(null)
                : null;
        return new OrderViewDto(
                order.getId(),
                order.getTableId(),
                order.getReservationId(),
                order.getGuests(),
                order.getStatus(),
                toItemDtos(items),
                order.getOpenedAt(),
                order.getCreatedBy(),
                invoiceId,
                table != null ? table.getCode() : null,
                table != null ? table.getArea() : null,
                toReservationSummary(res),
                totals.subtotal(),
                totals.vatRate(),
                totals.vatAmount(),
                totals.total(),
                count
        );
    }

    private Reservation findNextReservationToday(Long tableId) {
        LocalDate today = LocalDate.now(BusinessRules.ZONE);
        Instant dayStart = today.atStartOfDay(BusinessRules.ZONE).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(BusinessRules.ZONE).toInstant();
        return reservationRepository.findByStartTimeBetween(dayStart, dayEnd).stream()
                .filter(r -> r.getTableId().equals(tableId)
                        && ("PENDING".equals(r.getStatus()) || "CONFIRMED".equals(r.getStatus())))
                .min(Comparator.comparing(Reservation::getStartTime))
                .orElse(null);
    }

    private static ReservationSummaryDto toReservationSummary(Reservation r) {
        if (r == null) return null;
        return new ReservationSummaryDto(
                r.getId(), r.getCode(), r.getCustomerName(), r.getPhone(),
                r.getPartySize(), r.getStartTime(), r.getEndTime(), r.getStatus(), r.getNote()
        );
    }

    private static void requireOpen(Order order) {
        if (!"OPEN".equals(order.getStatus())) {
            throw new ConflictException("Đơn đã lập hóa đơn hoặc đã đóng, không thể sửa món. Dữ liệu đã được làm mới.");
        }
    }

    public record Totals(long subtotal, BigDecimal vatRate, long vatAmount, long total) {}
}
