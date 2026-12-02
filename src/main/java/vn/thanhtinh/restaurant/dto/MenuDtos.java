package vn.thanhtinh.restaurant.dto;

public final class MenuDtos {
    private MenuDtos() {}

    public record MenuUpsertRequest(
            String name,
            String category,
            Long price,
            String icon,
            String imageUrl,
            String description,
            String status
    ) {}

    public record MenuItemDto(
            Long id,
            String name,
            String category,
            long price,
            String icon,
            String imageUrl,
            String description,
            String status
    ) {}

    public record MenuStatusRequest(String status) {}
}
