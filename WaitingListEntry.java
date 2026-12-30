package eventhub.model;

import eventhub.util.Validators;
import java.time.LocalDateTime;

/** One student's place in an event's FIFO waiting list. */
public class WaitingListEntry {
    private final String entryId;
    private final String studentId;
    private final String eventId;
    private final LocalDateTime queuedAt;
    private WaitStatus status;

    public WaitingListEntry(String entryId, String studentId, String eventId, LocalDateTime queuedAt) {
        this(entryId, studentId, eventId, queuedAt, WaitStatus.WAITING);
    }

    public WaitingListEntry(String entryId, String studentId, String eventId,
                            LocalDateTime queuedAt, WaitStatus status) {
        this.entryId = Validators.requireId("Entry ID", entryId);
        this.studentId = Validators.requireId("Student ID", studentId);
        this.eventId = Validators.requireId("Event ID", eventId);
        if (queuedAt == null || status == null) {
            throw new IllegalArgumentException("Queue time and status are required.");
        }
        this.queuedAt = queuedAt;
        this.status = status;
    }

    public String getEntryId() { return entryId; }
    public String getStudentId() { return studentId; }
    public String getEventId() { return eventId; }
    public LocalDateTime getQueuedAt() { return queuedAt; }
    public WaitStatus getStatus() { return status; }
    public boolean isWaiting() { return status == WaitStatus.WAITING; }
    public void markLeft() { this.status = WaitStatus.CANCELLED; }
}
