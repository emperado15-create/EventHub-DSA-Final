package eventhub.model;

import java.time.LocalDateTime;

/** One entry of the recent-action history (immutable, so it is a record). */
public record ReservationAction(ActionType type, String reservationId, String eventId,
                                String studentId, LocalDateTime timestamp) { }
