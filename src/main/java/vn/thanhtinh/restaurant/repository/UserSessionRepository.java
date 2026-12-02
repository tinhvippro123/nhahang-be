package vn.thanhtinh.restaurant.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.thanhtinh.restaurant.entity.UserSession;

public interface UserSessionRepository extends JpaRepository<UserSession, String> {
}
