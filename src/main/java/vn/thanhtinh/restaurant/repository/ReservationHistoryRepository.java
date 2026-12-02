package vn.thanhtinh.restaurant.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.thanhtinh.restaurant.entity.ReservationHistory;

import java.util.Collection;
import java.util.List;

public interface ReservationHistoryRepository extends JpaRepository<ReservationHistory, Long> {
    List<ReservationHistory> findByReservationIdOrderByChangedAtAscIdAsc(Long reservationId);

    List<ReservationHistory> findByReservationIdInOrderByChangedAtAscIdAsc(Collection<Long> reservationIds);
}
