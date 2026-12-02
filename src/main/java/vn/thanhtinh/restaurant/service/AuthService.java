package vn.thanhtinh.restaurant.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.thanhtinh.restaurant.config.AppProperties;
import vn.thanhtinh.restaurant.dto.AuthDtos.LoginRequest;
import vn.thanhtinh.restaurant.dto.AuthDtos.LoginResponse;
import vn.thanhtinh.restaurant.dto.AuthDtos.UserDto;
import vn.thanhtinh.restaurant.entity.User;
import vn.thanhtinh.restaurant.entity.UserSession;
import vn.thanhtinh.restaurant.exception.UnauthorizedException;
import vn.thanhtinh.restaurant.exception.ValidationException;
import vn.thanhtinh.restaurant.repository.UserRepository;
import vn.thanhtinh.restaurant.repository.UserSessionRepository;
import vn.thanhtinh.restaurant.security.AuthenticatedUser;
import vn.thanhtinh.restaurant.security.JwtService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties appProperties;

    public AuthService(
            UserRepository userRepository,
            UserSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AppProperties appProperties
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.appProperties = appProperties;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String username = request.username() == null ? "" : request.username().trim().toLowerCase(Locale.ROOT);
        String password = request.password() == null ? "" : request.password();
        if (username.isEmpty() || password.isEmpty()) {
            throw new ValidationException("Vui lòng nhập tên đăng nhập và mật khẩu.");
        }

        User user = userRepository.findByUsernameIgnoreCase(username).orElse(null);
        // Thông báo lỗi giống nhau để không làm lộ tài khoản có tồn tại hay không (H.1)
        if (user == null || !user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new UnauthorizedException("Tên đăng nhập hoặc mật khẩu không đúng.");
        }

        String role = user.getPrimaryRoleName();
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        Instant now = Instant.now();
        Instant expiresAt = now.plus(appProperties.getJwt().getSessionHours(), ChronoUnit.HOURS);

        UserSession session = new UserSession();
        session.setId(sessionId);
        session.setUserId(user.getId());
        session.setCreatedAt(now);
        session.setExpiresAt(expiresAt);
        session.setRevoked(false);
        sessionRepository.save(session);

        String token = jwtService.issueToken(user.getId(), user.getUsername(), role, sessionId, expiresAt);
        return new LoginResponse(token, new UserDto(user.getId(), user.getUsername(), user.getFullName(), role));
    }

    public UserDto me(AuthenticatedUser principal) {
        if (principal == null) {
            throw new UnauthorizedException("Phiên đăng nhập đã hết hạn.");
        }
        return new UserDto(principal.id(), principal.username(), principal.fullName(), principal.role());
    }

    @Transactional
    public void logout(AuthenticatedUser principal) {
        if (principal == null || principal.sessionId() == null) {
            return;
        }
        sessionRepository.findById(principal.sessionId()).ifPresent(session -> {
            if (!session.isRevoked()) {
                session.setRevoked(true);
                session.setRevokedAt(Instant.now());
                sessionRepository.save(session);
            }
        });
    }
}
