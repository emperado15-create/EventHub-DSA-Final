package eventhub.gui;

import eventhub.model.Event;
import eventhub.model.Reservation;
import eventhub.model.Student;
import eventhub.model.WaitingListEntry;
import eventhub.service.EventHubSystem;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** Organizer view: every reservation record and the waiting list of one event. */
public class EventReservationsPanel extends JPanel {
    private final EventHubSystem system;
    private final Runnable onChanged;
    private final JComboBox<Ui.Item<String>> eventBox = new JComboBox<>();
    private final DefaultTableModel reservationModel =
            Ui.readOnlyModel("Reservation", "Student ID", "Student name", "Reserved at", "Status");
    private final DefaultTableModel waitingModel =
            Ui.readOnlyModel("Place", "Student ID", "Student name", "Waiting since");
    private final JTable reservationTable = new JTable(reservationModel);
    private final JTable waitingTable = new JTable(waitingModel);
    private final JLabel summary = Ui.muted(" ");
    private boolean updating;

    public EventReservationsPanel(EventHubSystem system, Runnable onChanged) {
        this.system = system;
        this.onChanged = onChanged;
        setLayout(new BorderLayout(8, 8));
        setBorder(Ui.padding(10));
        Ui.style(reservationTable);
        Ui.style(waitingTable);
        eventBox.setName("reservationEventBox");
        reservationTable.setName("organizerReservationTable");
        waitingTable.setName("organizerWaitingTable");
        eventBox.addActionListener(e -> {
            if (!updating) {
                Ui.guarded(this, this::showSelectedEvent);
            }
        });

        JButton cancel = Ui.button("Cancel selected reservation", this::cancelSelected);
        cancel.setName("organizerCancelButton");

        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        header.add(new JLabel("Event:"));
        header.add(eventBox);
        header.add(summary);
        add(header, BorderLayout.NORTH);

        JPanel top = new JPanel(new BorderLayout(4, 4));
        top.add(Ui.heading("Reservation records (newest first)"), BorderLayout.NORTH);
        top.add(new JScrollPane(reservationTable), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(cancel);
        top.add(buttons, BorderLayout.SOUTH);
        JPanel bottom = new JPanel(new BorderLayout(4, 4));
        bottom.add(Ui.heading("Waiting list (first in line at the top)"), BorderLayout.NORTH);
        bottom.add(new JScrollPane(waitingTable), BorderLayout.CENTER);
        JPanel center = new JPanel(new GridLayout(2, 1, 8, 8));
        center.add(top);
        center.add(bottom);
        add(center, BorderLayout.CENTER);
        refresh();
    }

    public void refresh() {
        String keep = selectedEventId();
        updating = true;
        eventBox.removeAllItems();
        for (Event e : system.catalog().allEvents()) {
            eventBox.addItem(new Ui.Item<>(e.getEventId() + " \u2013 " + e.getTitle(), e.getEventId()));
        }
        if (keep != null) {
            for (int i = 0; i < eventBox.getItemCount(); i++) {
                if (eventBox.getItemAt(i).value.equals(keep)) {
                    eventBox.setSelectedIndex(i);
                    break;
                }
            }
        }
        updating = false;
        showSelectedEvent();
    }

    private String selectedEventId() {
        @SuppressWarnings("unchecked")
        Ui.Item<String> item = (Ui.Item<String>) eventBox.getSelectedItem();
        return item == null ? null : item.value;
    }

    /** Selects an event in the box (used when jumping to an event). */
    public void selectEvent(String eventId) {
        for (int i = 0; i < eventBox.getItemCount(); i++) {
            if (eventBox.getItemAt(i).value.equals(eventId)) {
                eventBox.setSelectedIndex(i);
                return;
            }
        }
    }

    private void showSelectedEvent() {
        reservationModel.setRowCount(0);
        waitingModel.setRowCount(0);
        String id = selectedEventId();
        Event event = id == null ? null : system.catalog().findById(id);
        if (event == null) {
            summary.setText("No events yet.");
            return;
        }
        for (Reservation r : system.reservations().reservationsForEvent(id)) {
            reservationModel.addRow(new Object[]{r.getReservationId(), r.getStudentId(), nameOf(r.getStudentId()),
                Ui.format(r.getCreatedAt()), r.getStatus()});
        }
        int place = 1;
        for (WaitingListEntry w : system.reservations().waitingEntries(id)) {
            waitingModel.addRow(new Object[]{place++, w.getStudentId(), nameOf(w.getStudentId()), Ui.format(w.getQueuedAt())});
        }
        summary.setText("Capacity " + event.getCapacity() + "   Reserved " + event.getActiveReservationCount()
                + "   Available " + event.availableSlots() + "   Waiting " + (place - 1) + "   Status " + event.getStatus());
    }

    private String nameOf(String studentId) {
        Student s = system.reservations().findStudent(studentId);
        return s == null ? "" : s.name();
    }

    private void cancelSelected() {
        String id = Ui.selectedCell(reservationTable, 0);
        if (id == null) {
            Ui.dialogs().info(this, "Select a reservation", "Please select a reservation in the table first.");
            return;
        }
        if (!"ACTIVE".equals(Ui.selectedCell(reservationTable, 4))) {
            Ui.dialogs().info(this, "Already cancelled", "Only active reservations can be cancelled.");
            return;
        }
        if (Ui.dialogs().confirm(this, "Cancel reservation", "Cancel reservation " + id + " for student "
                + Ui.selectedCell(reservationTable, 1) + "?")) {
            Ui.dialogs().show(this, system.cancelReservation(id));
            onChanged.run();
        }
    }
}
