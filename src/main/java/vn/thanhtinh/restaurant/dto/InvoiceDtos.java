package vn.thanhtinh.restaurant.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class InvoiceDtos {
    private InvoiceDtos() {}

    public record PayInvoiceRequest(String method, Long receivedAmount, String idempotencyKey) {}

    public record InvoiceViewDto(
            Long id,
            String code,
            Long orderId,
            Long tableId,
            List<OrderDtos.OrderItemDto> items,
            long subtotal,
            BigDecimal vatRate,
            long vatAmount,
            long total,
            String status,
            String paymentMethod,
            Long receivedAmount,
            Long changeAmount,
            Instant createdAt,
            Instant paidAt,
            String createdBy,
            String paidBy,
            String idempotencyKey,
            String tableCode,
            String area,
            Integer guests,
            Instant openedAt,
            String reservationCode,
            String customerName,
            int itemsCount
    ) {}
}
