package vn.thanhtinh.restaurant.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.thanhtinh.restaurant.dto.AuthDtos.LoginRequest;
import vn.thanhtinh.restaurant.dto.AuthDtos.LoginResponse;
import vn.thanhtinh.restaurant.dto.AuthDtos.UserDto;
import vn.thanhtinh.restaurant.security.AuthenticatedUser;
import vn.thanhtinh.restaurant.service.AuthService;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.me(user);
    }

    @PostMapping("/logout")
    public Map<String, Boolean> logout(@AuthenticationPrincipal AuthenticatedUser user) {
        authService.logout(user);
        return Map.of("ok", true);
    }
}
