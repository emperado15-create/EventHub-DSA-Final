package eventhub.service;

/**
 * Outcome of a service operation. The GUI never sees exceptions for ordinary problems:
 * it shows {@link #message()} and uses {@link #code()} to choose a confirmation, warning or error style.
 *
 * @param code     machine-readable outcome (names follow the manuscript's pseudocode)
 * @param message  user-readable explanation
 * @param promoted number of waiting students promoted by this operation (0 when not applicable)
 */
public record Result(Code code, String message, int promoted) {

    public enum Code {
        // success outcomes
        CREATED, UPDATED, REMOVED, OK, CONFIRMED, WAITLISTED, CANCELLATION_SUCCESS, LEFT_WAITING_LIST,
        CAPACITY_BELOW_ACTIVE_WARNING,
        // rejected outcomes (stored data is left unchanged)
        INVALID_INPUT, EVENT_UNAVAILABLE, EVENT_IN_USE, DUPLICATE_EVENT, STUDENT_NOT_FOUND,
        DUPLICATE_RESERVATION, ALREADY_WAITLISTED, NOT_WAITLISTED, RESERVATION_NOT_ACTIVE
    }

    public static Result ok(Code code, String message) {
        return new Result(code, message, 0);
    }

    public static Result ok(Code code, String message, int promoted) {
        return new Result(code, message, promoted);
    }

    public static Result fail(Code code, String message) {
        return new Result(code, message, 0);
    }

    /** True when the request was accepted (including warnings). */
    public boolean isSuccess() {
        switch (code) {
            case CREATED: case UPDATED: case REMOVED: case OK: case CONFIRMED: case WAITLISTED:
            case CANCELLATION_SUCCESS: case LEFT_WAITING_LIST: case CAPACITY_BELOW_ACTIVE_WARNING:
                return true;
            default:
                return false;
        }
    }

    /** True when the result is accepted but the user should be warned. */
    public boolean isWarning() {
        return code == Code.CAPACITY_BELOW_ACTIVE_WARNING;
    }

    /** True when stored data changed, so the data files should be saved. */
    public boolean changedData() {
        return isSuccess() && code != Code.OK;
    }

    /** Same result with extra text appended to the message. */
    public Result withNote(String note) {
        return new Result(code, message + " " + note, promoted);
    }
}
