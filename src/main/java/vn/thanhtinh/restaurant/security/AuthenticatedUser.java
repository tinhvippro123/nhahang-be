package vn.thanhtinh.restaurant.security;

public record AuthenticatedUser(
        Long id,
        String username,
        String fullName,
        String role,
        String sessionId
) {
}
