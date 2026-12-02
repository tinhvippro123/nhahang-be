package vn.thanhtinh.restaurant.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.thanhtinh.restaurant.entity.Reservation;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    boolean existsByCode(String code);

    Optional<Reservation> findByCodeAndPhone(String code, String phone);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.code = :code AND r.phone = :phone")
    Optional<Reservation> findByCodeAndPhoneForUpdate(@Param("code") String code, @Param("phone") String phone);

    @Query("""
            SELECT COUNT(r) > 0 FROM Reservation r
            WHERE r.tableId = :tableId
              AND r.status IN :statuses
              AND r.startTime < :endTime
              AND r.endTime > :startTime
            """)
    boolean existsOverlapping(
            @Param("tableId") Long tableId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime,
            @Param("statuses") Collection<String> statuses
    );

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.status IN ('PENDING', 'CONFIRMED')
              AND r.startTime < :cutoff
            """)
    List<Reservation> findStaleBefore(@Param("cutoff") Instant cutoff);

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.tableId = :tableId
              AND r.status IN :statuses
              AND r.endTime > :now
            """)
    List<Reservation> findUpcomingByTableId(
            @Param("tableId") Long tableId,
            @Param("statuses") Collection<String> statuses,
            @Param("now") Instant now
    );

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.status IN :statuses
              AND r.endTime > :now
            """)
    List<Reservation> findAllUpcoming(
            @Param("statuses") Collection<String> statuses,
            @Param("now") Instant now
    );

    @Query("""
            SELECT r FROM Reservation r
            WHERE r.startTime >= :from AND r.startTime < :to
            ORDER BY r.startTime ASC
            """)
    List<Reservation> findByStartTimeBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("SELECT r FROM Reservation r ORDER BY r.startTime ASC")
    List<Reservation> findAllOrderByStartTimeAsc();
}
