package vn.thanhtinh.restaurant.dto;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(String username, String password) {}
    public record UserDto(Long id, String username, String fullName, String role) {}
    public record LoginResponse(String token, UserDto user) {}
}
