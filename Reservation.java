package eventhub.model;

import eventhub.util.Validators;
import java.time.LocalDateTime;

/** Links one student to one event. Cancelled reservations are kept with a status, not deleted. */
public class Reservation {
    private final String reservationId;
    private final String studentId;
    private final String eventId;
    private final LocalDateTime createdAt;
    private ReservationStatus status;

    public Reservation(String reservationId, String studentId, String eventId, LocalDateTime createdAt) {
        this(reservationId, studentId, eventId, createdAt, ReservationStatus.ACTIVE);
    }

    public Reservation(String reservationId, String studentId, String eventId,
                       LocalDateTime createdAt, ReservationStatus status) {
        this.reservationId = Validators.requireId("Reservation ID", reservationId);
        this.studentId = Validators.requireId("Student ID", studentId);
        this.eventId = Validators.requireId("Event ID", eventId);
        if (createdAt == null || status == null) {
            throw new IllegalArgumentException("Reservation time and status are required.");
        }
        this.createdAt = createdAt;
        this.status = status;
    }

    public String getReservationId() { return reservationId; }
    public String getStudentId() { return studentId; }
    public String getEventId() { return eventId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public ReservationStatus getStatus() { return status; }
    public boolean isActive() { return status == ReservationStatus.ACTIVE; }
    public void cancel() { this.status = ReservationStatus.CANCELLED; }

    /** Composite key used by the active-reservation hash table. */
    public String activeKey() { return studentId + "|" + eventId; }
}
