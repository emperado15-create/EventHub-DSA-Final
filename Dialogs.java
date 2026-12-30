package eventhub.gui;

import eventhub.service.Result;
import java.awt.Component;

/**
 * Every pop-up message or question of the GUI goes through this interface, so the screens never
 * block on a real dialog in automated tests (tests install a recording implementation).
 */
public interface Dialogs {
    /** Shows the outcome of a service call with an icon that matches its kind (done, warning, problem). */
    void show(Component parent, Result result);

    void info(Component parent, String title, String message);

    void warn(Component parent, String title, String message);

    void error(Component parent, String title, String message);

    /** Yes/No question. Returns true for Yes. */
    boolean confirm(Component parent, String title, String message);

    /** Asks for a whole number between min and max. Returns null when cancelled. */
    Integer askNumber(Component parent, String title, String message, int initial, int min, int max);
}
