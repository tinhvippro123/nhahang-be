package vn.thanhtinh.restaurant.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.thanhtinh.restaurant.entity.Order;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    Optional<Order> findFirstByTableIdAndStatusIn(Long tableId, Collection<String> statuses);

    List<Order> findByStatusIn(Collection<String> statuses);

    Optional<Order> findByReservationId(Long reservationId);

    List<Order> findByReservationIdIn(Collection<Long> reservationIds);

    boolean existsByTableIdAndStatusIn(Long tableId, Collection<String> statuses);
}
