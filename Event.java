package eventhub.model;

import eventhub.ds.LinkedQueue;
import eventhub.util.Validators;
import java.time.LocalDateTime;

/**
 * A campus event that can be reserved. It owns its own FIFO waiting list
 * (a custom LinkedQueue) and a maintained count of active reservations.
 * The count is changed only through the reservation services.
 */
public class Event {
    private final String eventId;
    private String title;
    private String description;
    private LocalDateTime startDateTime;
    private int capacity;
    private int activeReservationCount;
    private EventStatus status;
    private final LinkedQueue<WaitingListEntry> waitQueue = new LinkedQueue<>();

    public Event(String eventId, String title, String description, LocalDateTime startDateTime, int capacity) {
        this.eventId = Validators.requireId("Event ID", eventId);
        this.title = Validators.requireText("Event title", title, 100);
        this.description = Validators.optionalText("Description", description, 500);
        if (startDateTime == null) {
            throw new IllegalArgumentException("Start date and time are required.");
        }
        this.startDateTime = startDateTime;
        this.capacity = Validators.requirePositive("Capacity", capacity);
        this.status = EventStatus.OPEN;
    }

    public String getEventId() { return eventId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public LocalDateTime getStartDateTime() { return startDateTime; }
    public int getCapacity() { return capacity; }
    public int getActiveReservationCount() { return activeReservationCount; }
    public EventStatus getStatus() { return status; }
    public boolean isOpen() { return status == EventStatus.OPEN; }
    public LinkedQueue<WaitingListEntry> getWaitQueue() { return waitQueue; }

    /** Remaining places; never negative, even when capacity was lowered below the active count. */
    public int availableSlots() { return Math.max(0, capacity - activeReservationCount); }

    public EventKey key() { return new EventKey(startDateTime, eventId); }

    public void setTitle(String title) { this.title = Validators.requireText("Event title", title, 100); }
    public void setDescription(String d) { this.description = Validators.optionalText("Description", d, 500); }
    public void setStartDateTime(LocalDateTime t) {
        if (t == null) throw new IllegalArgumentException("Start date and time are required.");
        this.startDateTime = t;
    }
    public void setCapacity(int capacity) { this.capacity = Validators.requirePositive("Capacity", capacity); }
    public void setStatus(EventStatus status) {
        if (status == null) throw new IllegalArgumentException("Status is required.");
        this.status = status;
    }

    public void incrementActive() { activeReservationCount++; }

    public void decrementActive() {
        if (activeReservationCount == 0) {
            throw new IllegalStateException("Active reservation count cannot go below zero.");
        }
        activeReservationCount--;
    }

    /** Used only when loading saved data. */
    public void restoreActiveCount(int count) {
        if (count < 0) throw new IllegalArgumentException("Active count cannot be negative.");
        this.activeReservationCount = count;
    }
}
