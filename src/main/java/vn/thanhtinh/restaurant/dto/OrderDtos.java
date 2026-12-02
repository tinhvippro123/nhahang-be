package vn.thanhtinh.restaurant.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {}

    public record OpenWalkInRequest(Long tableId, Integer guests) {}
    public record AddOrderItemRequest(Long menuItemId, Integer quantity) {}
    public record UpdateOrderItemRequest(Integer quantity) {}

    public record OrderItemDto(
            Long id,
            Long menuItemId,
            String name,
            String icon,
            Integer quantity,
            long unitPriceSnapshot
    ) {}

    public record ReservationSummaryDto(
            Long id,
            String code,
            String customerName,
            String phone,
            Integer partySize,
            Instant startTime,
            Instant endTime,
            String status,
            String note
    ) {}

    public record OrderViewDto(
            Long id,
            Long tableId,
            Long reservationId,
            Integer guests,
            String status,
            List<OrderItemDto> items,
            Instant openedAt,
            String createdBy,
            Long invoiceId,
            String tableCode,
            String area,
            ReservationSummaryDto reservation,
            long subtotal,
            BigDecimal vatRate,
            long vatAmount,
            long total,
            int itemsCount
    ) {}

    public record FloorOrderSummaryDto(
            Long id,
            String status,
            Integer guests,
            Instant openedAt,
            long total,
            int itemsCount
    ) {}

    public record FloorTableDto(
            Long id,
            String code,
            String area,
            Integer capacity,
            String status,
            String liveStatus,
            FloorOrderSummaryDto order,
            ReservationSummaryDto nextReservation
    ) {}

    public record TableSummaryDto(
            Long id,
            String code,
            String area,
            Integer capacity,
            String status,
            String note
    ) {}

    public record TableDetailDto(
            TableSummaryDto table,
            OrderViewDto order,
            ReservationSummaryDto nextReservation
    ) {}
}
