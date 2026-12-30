package eventhub.model;

/** Only ACTIVE reservations occupy one slot of an event's capacity. */
public enum ReservationStatus { ACTIVE, CANCELLED }
