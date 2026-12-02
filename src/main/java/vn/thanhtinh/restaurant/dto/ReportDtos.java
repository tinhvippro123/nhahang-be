package vn.thanhtinh.restaurant.dto;

import java.time.Instant;
import java.util.List;

public final class ReportDtos {
    private ReportDtos() {}

    public record TodayStatsDto(
            long reservations,
            long pending,
            long confirmed,
            long checkedIn,
            long completed,
            long cancelled,
            long expired,
            long guests,
            long revenue,
            long paidInvoices,
            long unpaidInvoices,
            long servingTables,
            long activeTables
    ) {}

    public record UpcomingReservationDto(
            Long id,
            String code,
            String customerName,
            String phone,
            Integer partySize,
            Instant startTime,
            String status,
            String tableCode
    ) {}

    public record DailyRevenuePointDto(String date, long revenue) {}

    public record TopItemDto(String name, String icon, long quantity, long revenue) {}

    public record DashboardResponse(
            TodayStatsDto today,
            List<UpcomingReservationDto> upcoming,
            List<DailyRevenuePointDto> revenue7d,
            List<TopItemDto> topItems7d
    ) {}

    public record SummaryTotalsDto(
            long revenue,
            long invoiceCount,
            long avgInvoice,
            long reservations,
            long cancelled,
            long noShow,
            double cancelRate,
            double onlineShare
    ) {}

    public record DailySummaryRowDto(
            String date,
            long revenue,
            long invoiceCount,
            long reservations,
            long completed,
            long cancelled,
            long noShow,
            long guests
    ) {}

    public record PaymentMethodStatDto(String method, String label, long count, long amount) {}

    public record ReportSummaryResponse(
            String from,
            String to,
            SummaryTotalsDto totals,
            List<DailySummaryRowDto> daily,
            List<TopItemDto> topItems,
            List<PaymentMethodStatDto> byMethod
    ) {}
}
