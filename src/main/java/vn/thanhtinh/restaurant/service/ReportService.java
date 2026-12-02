package vn.thanhtinh.restaurant.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.BusinessRules;
import vn.thanhtinh.restaurant.dto.ReportDtos.*;
import vn.thanhtinh.restaurant.entity.DiningTable;
import vn.thanhtinh.restaurant.entity.Invoice;
import vn.thanhtinh.restaurant.entity.OrderItem;
import vn.thanhtinh.restaurant.entity.Reservation;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.DiningTableRepository;
import vn.thanhtinh.restaurant.repository.InvoiceRepository;
import vn.thanhtinh.restaurant.repository.OrderItemRepository;
import vn.thanhtinh.restaurant.repository.OrderRepository;
import vn.thanhtinh.restaurant.repository.ReservationRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Thống kê đặt bàn và doanh thu (L.1).
 * Doanh thu CHỈ tính từ các hóa đơn đã thanh toán (status = 'PAID') theo ngày thanh toán.
 */
@Service
public class ReportService {

    private final ReservationRepository reservationRepository;
    private final InvoiceRepository invoiceRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final DiningTableRepository tableRepository;

    public ReportService(
            ReservationRepository reservationRepository,
            InvoiceRepository invoiceRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            DiningTableRepository tableRepository
    ) {
        this.reservationRepository = reservationRepository;
        this.invoiceRepository = invoiceRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.tableRepository = tableRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(BusinessRules.ZONE);
        LocalDate from7 = today.minusDays(6);

        Instant todayStart = today.atStartOfDay(BusinessRules.ZONE).toInstant();
        Instant todayEnd = today.plusDays(1).atStartOfDay(BusinessRules.ZONE).toInstant();
        Instant start7 = from7.atStartOfDay(BusinessRules.ZONE).toInstant();

        List<Reservation> todayRes = reservationRepository.findByStartTimeBetween(todayStart, todayEnd);
        List<Invoice> paid7d = invoiceRepository.findByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan("PAID", start7, todayEnd);

        List<Invoice> paidToday = paid7d.stream()
                .filter(i -> i.getPaidAt().atZone(BusinessRules.ZONE).toLocalDate().equals(today))
                .toList();

        long activeTables = tableRepository.findAll().stream().filter(t -> "ACTIVE".equals(t.getStatus())).count();
        long servingTables = orderRepository.findByStatusIn(BusinessRules.ACTIVE_ORDER_STATUSES).stream()
                .map(o -> o.getTableId()).distinct().count();
        long unpaidInvoices = invoiceRepository.countByStatus("UNPAID");

        TodayStatsDto todayStats = new TodayStatsDto(
                todayRes.size(),
                countStatus(todayRes, "PENDING"),
                countStatus(todayRes, "CONFIRMED"),
                countStatus(todayRes, "CHECKED_IN"),
                countStatus(todayRes, "COMPLETED"),
                countStatus(todayRes, "CANCELLED"),
                countStatus(todayRes, "EXPIRED"),
                todayRes.stream()
                        .filter(r -> !"CANCELLED".equals(r.getStatus()) && !"EXPIRED".equals(r.getStatus()))
                        .mapToLong(Reservation::getPartySize).sum(),
                paidToday.stream().mapToLong(i -> i.getTotal().longValueExact()).sum(),
                paidToday.size(),
                unpaidInvoices,
                servingTables,
                activeTables
        );

        Map<Long, DiningTable> tableMap = tableRepository.findAll().stream()
                .collect(Collectors.toMap(DiningTable::getId, Function.identity()));
        Instant upcomingCutoff = now.minus(BusinessRules.GRACE_MINUTES, ChronoUnit.MINUTES);
        List<UpcomingReservationDto> upcoming = todayRes.stream()
                .filter(r -> ("PENDING".equals(r.getStatus()) || "CONFIRMED".equals(r.getStatus()))
                        && !r.getStartTime().isBefore(upcomingCutoff))
                .sorted(Comparator.comparing(Reservation::getStartTime))
                .limit(8)
                .map(r -> new UpcomingReservationDto(
                        r.getId(), r.getCode(), r.getCustomerName(), r.getPhone(),
                        r.getPartySize(), r.getStartTime(), r.getStatus(),
                        tableMap.containsKey(r.getTableId()) ? tableMap.get(r.getTableId()).getCode() : null
                ))
                .toList();

        Map<LocalDate, Long> revByDate = paid7d.stream().collect(Collectors.groupingBy(
                i -> i.getPaidAt().atZone(BusinessRules.ZONE).toLocalDate(),
                Collectors.summingLong(i -> i.getTotal().longValueExact())
        ));
        List<DailyRevenuePointDto> revenue7d = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = from7.plusDays(i);
            revenue7d.add(new DailyRevenuePointDto(d.toString(), revByDate.getOrDefault(d, 0L)));
        }

        List<TopItemDto> topItems7d = computeTopItems(paid7d, 5);
        return new DashboardResponse(todayStats, upcoming, revenue7d, topItems7d);
    }

    @Transactional(readOnly = true)
    public ReportSummaryResponse summary(String fromStr, String toStr) {
        LocalDate from;
        LocalDate to;
        try {
            from = LocalDate.parse(fromStr == null ? "" : fromStr.trim());
            to = LocalDate.parse(toStr == null ? "" : toStr.trim());
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Khoảng ngày không hợp lệ.");
        }
        if (from.isAfter(to)) {
            throw new ValidationException("Khoảng ngày không hợp lệ.");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > BusinessRules.MAX_REPORT_RANGE_DAYS) {
            throw new ValidationException("Khoảng ngày tối đa " + BusinessRules.MAX_REPORT_RANGE_DAYS + " ngày.");
        }

        Instant rangeStart = from.atStartOfDay(BusinessRules.ZONE).toInstant();
        Instant rangeEnd = to.plusDays(1).atStartOfDay(BusinessRules.ZONE).toInstant();

        List<Invoice> paid = invoiceRepository.findByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan("PAID", rangeStart, rangeEnd);
        List<Reservation> res = reservationRepository.findByStartTimeBetween(rangeStart, rangeEnd);

        Map<LocalDate, List<Invoice>> paidByDay = paid.stream()
                .collect(Collectors.groupingBy(i -> i.getPaidAt().atZone(BusinessRules.ZONE).toLocalDate()));
        Map<LocalDate, List<Reservation>> resByDay = res.stream()
                .collect(Collectors.groupingBy(r -> r.getStartTime().atZone(BusinessRules.ZONE).toLocalDate()));

        List<DailySummaryRowDto> daily = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            List<Invoice> invDay = paidByDay.getOrDefault(d, List.of());
            List<Reservation> resDay = resByDay.getOrDefault(d, List.of());
            daily.add(new DailySummaryRowDto(
                    d.toString(),
                    invDay.stream().mapToLong(i -> i.getTotal().longValueExact()).sum(),
                    invDay.size(),
                    resDay.size(),
                    resDay.stream().filter(r -> "COMPLETED".equals(r.getStatus()) || "CHECKED_IN".equals(r.getStatus())).count(),
                    countStatus(resDay, "CANCELLED"),
                    countStatus(resDay, "EXPIRED"),
                    resDay.stream()
                            .filter(r -> !"CANCELLED".equals(r.getStatus()) && !"EXPIRED".equals(r.getStatus()))
                            .mapToLong(Reservation::getPartySize).sum()
            ));
        }

        long revenue = paid.stream().mapToLong(i -> i.getTotal().longValueExact()).sum();
        long cancelled = countStatus(res, "CANCELLED");
        long noShow = countStatus(res, "EXPIRED");
        long resTotal = res.size();
        SummaryTotalsDto totals = new SummaryTotalsDto(
                revenue,
                paid.size(),
                paid.isEmpty() ? 0L : Math.round((double) revenue / paid.size()),
                resTotal,
                cancelled,
                noShow,
                resTotal == 0 ? 0.0 : (double) (cancelled + noShow) / resTotal,
                resTotal == 0 ? 0.0 : (double) res.stream().filter(r -> "ONLINE".equals(r.getSource())).count() / resTotal
        );

        List<TopItemDto> topItems = computeTopItems(paid, 8);

        Map<String, String> methodLabels = Map.of(
                "CASH", "Tiền mặt",
                "CARD", "Thẻ ngân hàng",
                "TRANSFER", "Chuyển khoản"
        );
        List<PaymentMethodStatDto> byMethod = List.of("CASH", "CARD", "TRANSFER").stream().map(m -> {
            List<Invoice> list = paid.stream().filter(i -> m.equals(i.getPaymentMethod())).toList();
            return new PaymentMethodStatDto(
                    m,
                    methodLabels.get(m),
                    list.size(),
                    list.stream().mapToLong(i -> i.getTotal().longValueExact()).sum()
            );
        }).toList();

        return new ReportSummaryResponse(from.toString(), to.toString(), totals, daily, topItems, byMethod);
    }

    private List<TopItemDto> computeTopItems(List<Invoice> paidInvoices, int limit) {
        if (paidInvoices.isEmpty()) return List.of();
        List<Long> orderIds = paidInvoices.stream().map(Invoice::getOrderId).toList();
        List<OrderItem> items = orderItemRepository.findByOrderIdInOrderByIdAsc(orderIds);

        Map<Long, ItemAgg> map = new LinkedHashMap<>();
        for (OrderItem i : items) {
            ItemAgg agg = map.computeIfAbsent(i.getMenuItemId(), k -> new ItemAgg(i.getItemName(), i.getItemIcon()));
            agg.qty += i.getQuantity();
            agg.rev += i.getUnitPriceSnapshot().longValueExact() * i.getQuantity();
        }
        return map.values().stream()
                .sorted(Comparator.comparingLong((ItemAgg a) -> a.qty).reversed())
                .limit(limit)
                .map(a -> new TopItemDto(a.name, a.icon, a.qty, a.rev))
                .toList();
    }

    private static long countStatus(List<Reservation> list, String status) {
        return list.stream().filter(r -> status.equals(r.getStatus())).count();
    }

    private static class ItemAgg {
        final String name;
        final String icon;
        long qty;
        long rev;

        ItemAgg(String name, String icon) {
            this.name = name;
            this.icon = icon;
        }
    }
}
