package vn.thanhtinh.restaurant.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.thanhtinh.restaurant.entity.Invoice;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.id = :id")
    Optional<Invoice> findByIdForUpdate(@Param("id") Long id);

    Optional<Invoice> findByOrderId(Long orderId);

    List<Invoice> findByOrderIdIn(Collection<Long> orderIds);

    List<Invoice> findAllByOrderByCreatedAtDesc();

    List<Invoice> findByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(String status, Instant from, Instant to);

    long countByStatus(String status);
}
