package eventhub.gui;

import eventhub.model.Event;
import eventhub.service.Result;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.text.ParseException;
import java.time.LocalDateTime;
import java.util.Calendar;
import java.util.Date;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerDateModel;
import javax.swing.SpinnerNumberModel;

/**
 * Form used by the organizer to add an event or to edit its details. It is a plain panel so it can be tested without
 * opening a window; {@link EventFormDialog} shows it in a dialog.
 */
public class EventFormPanel extends JPanel {

    /** Called when the organizer presses Save. The result decides whether the dialog closes. */
    public interface Submit {
        Result apply(String id, String title, String description, LocalDateTime start, int capacity);
    }

    private final JTextField idField = new JTextField(18);
    private final JTextField titleField = new JTextField(28);
    private final JTextArea descriptionArea = new JTextArea(4, 28);
    private final JSpinner startSpinner = new JSpinner(new SpinnerDateModel(new Date(), null, null, Calendar.MINUTE));
    private final JSpinner capacitySpinner = new JSpinner(new SpinnerNumberModel(30, 1, 100000, 1));
    private final Submit submit;
    private Runnable onClose = () -> { };
    private final JButton saveButton;

    private EventFormPanel(Submit submit) {
        this.submit = submit;
        idField.setName("idField");
        titleField.setName("titleField");
        descriptionArea.setName("descriptionArea");
        startSpinner.setName("startSpinner");
        capacitySpinner.setName("capacitySpinner");
        startSpinner.setEditor(new JSpinner.DateEditor(startSpinner, "yyyy-MM-dd HH:mm"));
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(Ui.padding(14));
        addRow(form, 0, "Event ID", idField);
        addRow(form, 1, "Title", titleField);
        addRow(form, 2, "Description (optional)", new JScrollPane(descriptionArea));
        addRow(form, 3, "Start (yyyy-MM-dd HH:mm)", startSpinner);
        addRow(form, 4, "Capacity", capacitySpinner);

        saveButton = Ui.button("Save", this::submit);
        saveButton.setName("saveButton");
        JButton cancel = Ui.button("Cancel", () -> onClose.run());
        cancel.setName("cancelButton");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(saveButton);

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
    }

    /** What to do when the form is finished (saved successfully or cancelled). */
    public void setOnClose(Runnable onClose) {
        this.onClose = onClose;
    }

    public JButton saveButton() {
        return saveButton;
    }

    public static EventFormPanel forAdd(Submit submit) {
        EventFormPanel d = new EventFormPanel(submit);
        Calendar tomorrow = Calendar.getInstance();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        tomorrow.set(Calendar.HOUR_OF_DAY, 9);
        tomorrow.set(Calendar.MINUTE, 0);
        d.startSpinner.setValue(tomorrow.getTime());
        return d;
    }

    /** The ID and the capacity cannot be changed here (capacity has its own action because it affects the waiting list). */
    public static EventFormPanel forEdit(Event event, Submit submit) {
        EventFormPanel d = new EventFormPanel(submit);
        d.fill(event.getEventId(), event.getTitle(), event.getDescription(), event.getStartDateTime(), event.getCapacity());
        d.idField.setEditable(false);
        d.capacitySpinner.setEnabled(false);
        return d;
    }

    public void fill(String id, String title, String description, LocalDateTime start, int capacity) {
        idField.setText(id);
        titleField.setText(title);
        descriptionArea.setText(description);
        startSpinner.setValue(Ui.toDate(start));
        capacitySpinner.setValue(capacity);
    }

    /** Runs the save action. Returns true if it was accepted (the dialog is then closed). */
    public boolean submit() {
        try {
            startSpinner.commitEdit();
            capacitySpinner.commitEdit();
        } catch (ParseException ex) {
            Ui.dialogs().error(this, "Invalid value", "Please enter the date as yyyy-MM-dd HH:mm and the capacity as a whole number.");
            return false;
        }
        Result result = submit.apply(idField.getText(), titleField.getText(), descriptionArea.getText(),
                Ui.toLocal((Date) startSpinner.getValue()), (Integer) capacitySpinner.getValue());
        Ui.dialogs().show(this, result);
        if (result.isSuccess()) {
            onClose.run();
            return true;
        }
        return false;
    }

    private static void addRow(JPanel form, int row, String label, Component field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.NORTHWEST;
        c.gridx = 0;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        form.add(field, c);
    }
}
