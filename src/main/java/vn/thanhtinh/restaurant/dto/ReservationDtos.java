package vn.thanhtinh.restaurant.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ReservationDtos {
    private ReservationDtos() {}

    public record AvailabilityResponse(
            Instant startTime,
            Instant endTime,
            int partySize,
            List<TableDtos.TableOptionDto> tables,
            Instant searchedAt
    ) {}

    public record CreateReservationRequest(
            Long tableId,
            Instant startTime,
            Instant endTime,
            Integer partySize,
            String customerName,
            String phone,
            String email,
            String note
    ) {}

    public record CancelRequest(String reason) {}
    public record CustomerCancelRequest(String code, String phone) {}

    public record PublicHistoryDto(String status, Instant at) {}

    public record PublicReservationDto(
            String code,
            String status,
            String customerName,
            String phone,
            Integer partySize,
            Instant startTime,
            Instant endTime,
            String tableCode,
            String area,
            String note,
            Instant createdAt,
            boolean canCancel,
            List<PublicHistoryDto> history
    ) {}

    public record AdminHistoryDto(String status, Instant at, String by, String note) {}

    public record AdminReservationDto(
            Long id,
            String code,
            Long tableId,
            Integer partySize,
            Instant startTime,
            Instant endTime,
            String customerName,
            String phone,
            String email,
            String note,
            String status,
            String source,
            Instant createdAt,
            Instant updatedAt,
            List<AdminHistoryDto> history,
            String tableCode,
            String area,
            Integer capacity,
            Long orderId
    ) {}

    public record ReservationListResponse(
            List<AdminReservationDto> items,
            Map<String, Long> counts
    ) {}
}
