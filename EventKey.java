package eventhub.model;

import java.time.LocalDateTime;

/**
 * Key of the event date index (binary search tree): start date-time first,
 * event identifier second as a tie-breaker, so two events that start at the
 * same time never produce equal keys.
 */
public record EventKey(LocalDateTime startDateTime, String eventId) implements Comparable<EventKey> {
    public EventKey {
        if (startDateTime == null || eventId == null) {
            throw new IllegalArgumentException("Event key needs a start date-time and an event ID.");
        }
    }

    @Override
    public int compareTo(EventKey other) {
        int c = startDateTime.compareTo(other.startDateTime);
        return c != 0 ? c : eventId.compareTo(other.eventId);
    }
}
