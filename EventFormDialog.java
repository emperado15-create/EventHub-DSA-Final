package eventhub.gui;

import java.awt.Component;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/** Shows an {@link EventFormPanel} in a modal dialog window (the only window code of the form). */
public final class EventFormDialog {
    private EventFormDialog() { }

    /** Opens the dialog and returns when it is closed (saved or cancelled). */
    public static void show(Component parent, String title, EventFormPanel form) {
        JDialog dialog = new JDialog(parent == null ? null : SwingUtilities.getWindowAncestor(parent), title,
                JDialog.ModalityType.APPLICATION_MODAL);
        form.setOnClose(dialog::dispose);
        dialog.setContentPane(form);
        dialog.getRootPane().setDefaultButton(form.saveButton());
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
