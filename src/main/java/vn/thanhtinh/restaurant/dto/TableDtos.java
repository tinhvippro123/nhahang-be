package vn.thanhtinh.restaurant.dto;

import java.time.Instant;

public final class TableDtos {
    private TableDtos() {}

    public record TableUpsertRequest(String code, String area, Integer capacity, String status, String note) {}
    public record TableStatusRequest(String status) {}

    public record TableAdminDto(
            Long id,
            String code,
            String area,
            Integer capacity,
            String status,
            String note,
            Instant createdAt,
            long upcomingReservations,
            boolean inService
    ) {}

    public record TableOptionDto(
            Long id,
            String code,
            String area,
            Integer capacity,
            String note
    ) {}
}
