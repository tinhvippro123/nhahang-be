package vn.thanhtinh.restaurant.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.thanhtinh.restaurant.entity.PaymentLog;

public interface PaymentLogRepository extends JpaRepository<PaymentLog, Long> {
}
