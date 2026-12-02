package vn.thanhtinh.restaurant.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "reservation_histories")
public class ReservationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt = Instant.now();

    @Column(nullable = false, length = 80)
    private String actor;

    @Column(nullable = false, length = 200)
    private String note = "";

    public Long getId() { return id; }
    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getChangedAt() { return changedAt; }
    public void setChangedAt(Instant changedAt) { this.changedAt = changedAt; }
    public String getActor() { return actor; }
    public void setActor(String actor) { this.actor = actor; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
