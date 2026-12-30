package eventhub.gui;

import eventhub.service.Result;
import java.awt.Component;
import javax.swing.JOptionPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

/** Default dialogs, built on JOptionPane. */
public class SwingDialogs implements Dialogs {

    @Override
    public void show(Component parent, Result result) {
        if (result.isWarning()) {
            JOptionPane.showMessageDialog(parent, result.message(), "Please note", JOptionPane.WARNING_MESSAGE);
        } else if (result.isSuccess()) {
            String title = result.code() == Result.Code.WAITLISTED ? "Waiting list" : "Done";
            JOptionPane.showMessageDialog(parent, result.message(), title, JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(parent, result.message(), "Could not complete the request",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    @Override
    public void info(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public void warn(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.WARNING_MESSAGE);
    }

    @Override
    public void error(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
    }

    @Override
    public boolean confirm(Component parent, String title, String message) {
        return JOptionPane.showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    @Override
    public Integer askNumber(Component parent, String title, String message, int initial, int min, int max) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(initial, min, max, 1));
        Object[] content = {message, spinner};
        int choice = JOptionPane.showConfirmDialog(parent, content, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE);
        return choice == JOptionPane.OK_OPTION ? (Integer) spinner.getValue() : null;
    }
}
