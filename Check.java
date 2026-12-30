package eventhub.test;

import java.util.Objects;

/** Tiny assertion helpers that throw AssertionError (caught by TestRunner). */
public final class Check {
    private Check() { }

    public static void isTrue(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void equal(Object expected, Object actual, String label) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** Runs the action and requires it to throw the given exception type. */
    public static void throwsException(Class<? extends Throwable> type, Runnable action, String label) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) return;
            throw new AssertionError(label + ": expected " + type.getSimpleName() + " but got " + t);
        }
        throw new AssertionError(label + ": expected " + type.getSimpleName() + " but nothing was thrown");
    }
}
