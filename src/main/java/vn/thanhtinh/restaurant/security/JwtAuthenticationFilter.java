package vn.thanhtinh.restaurant.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.thanhtinh.restaurant.entity.User;
import vn.thanhtinh.restaurant.entity.UserSession;
import vn.thanhtinh.restaurant.repository.UserRepository;
import vn.thanhtinh.restaurant.repository.UserSessionRepository;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Xác thực Bearer JWT và đối chiếu bảng user_sessions để hỗ trợ đăng xuất / thu hồi phiên ngay lập tức (H.2).
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserSessionRepository sessionRepository;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserSessionRepository sessionRepository, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (!token.isEmpty()) {
                try {
                    Claims claims = jwtService.parseClaims(token);
                    String sessionId = claims.getId();
                    Long userId = claims.get("uid", Long.class);
                    if (sessionId != null && userId != null) {
                        UserSession session = sessionRepository.findById(sessionId).orElse(null);
                        if (session != null && !session.isRevoked() && session.getExpiresAt().isAfter(Instant.now())) {
                            User user = userRepository.findById(userId).orElse(null);
                            if (user != null && user.isActive()) {
                                String role = user.getPrimaryRoleName();
                                AuthenticatedUser principal = new AuthenticatedUser(
                                        user.getId(),
                                        user.getUsername(),
                                        user.getFullName(),
                                        role,
                                        sessionId
                                );
                                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                        principal,
                                        null,
                                        List.of(new SimpleGrantedAuthority("ROLE_" + role))
                                );
                                SecurityContextHolder.getContext().setAuthentication(auth);
                            }
                        }
                    }
                } catch (JwtException | IllegalArgumentException ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
