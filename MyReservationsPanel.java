package eventhub.gui;

import eventhub.model.Event;
import eventhub.model.Reservation;
import eventhub.model.WaitingListEntry;
import eventhub.service.EventHubSystem;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** A student's own reservations (newest first) and waiting-list places. */
public class MyReservationsPanel extends JPanel {
    private final EventHubSystem system;
    private final Session session;
    private final Runnable onChanged;
    private final DefaultTableModel reservationModel =
            Ui.readOnlyModel("Reservation", "Event", "Event date", "Reserved at", "Status");
    private final DefaultTableModel waitingModel =
            Ui.readOnlyModel("Event", "Event ID", "Your place", "Waiting since");
    private final JTable reservationTable = new JTable(reservationModel);
    private final JTable waitingTable = new JTable(waitingModel);

    public MyReservationsPanel(EventHubSystem system, Session session, Runnable onChanged) {
        this.system = system;
        this.session = session;
        this.onChanged = onChanged;
        setLayout(new BorderLayout(8, 8));
        setBorder(Ui.padding(10));
        Ui.style(reservationTable);
        Ui.style(waitingTable);
        reservationTable.setName("reservationTable");
        waitingTable.setName("waitingTable");
        reservationTable.getColumnModel().getColumn(1).setPreferredWidth(260);
        waitingTable.getColumnModel().getColumn(0).setPreferredWidth(260);

        JButton cancel = Ui.button("Cancel selected reservation", this::cancelSelected);
        cancel.setName("cancelReservationButton");
        JButton leave = Ui.button("Leave selected waiting list", this::leaveSelected);
        leave.setName("leaveWaitingButton");

        JPanel top = new JPanel(new BorderLayout(4, 4));
        top.add(Ui.heading("My reservations (newest first)"), BorderLayout.NORTH);
        top.add(new JScrollPane(reservationTable), BorderLayout.CENTER);
        JPanel topButtons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topButtons.add(cancel);
        top.add(topButtons, BorderLayout.SOUTH);

        JPanel bottom = new JPanel(new BorderLayout(4, 4));
        bottom.add(Ui.heading("My waiting-list places"), BorderLayout.NORTH);
        bottom.add(new JScrollPane(waitingTable), BorderLayout.CENTER);
        JPanel bottomButtons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottomButtons.add(leave);
        bottom.add(bottomButtons, BorderLayout.SOUTH);

        JPanel center = new JPanel(new GridLayout(2, 1, 8, 8));
        center.add(top);
        center.add(bottom);
        add(center, BorderLayout.CENTER);
        refresh();
    }

    public void refresh() {
        reservationModel.setRowCount(0);
        for (Reservation r : system.reservations().reservationsForStudent(session.studentId())) {
            Event e = system.catalog().findById(r.getEventId());
            reservationModel.addRow(new Object[]{r.getReservationId(),
                e == null ? r.getEventId() + " (removed event)" : e.getTitle(),
                e == null ? "" : Ui.format(e.getStartDateTime()),
                Ui.format(r.getCreatedAt()), r.getStatus()});
        }
        waitingModel.setRowCount(0);
        for (WaitingListEntry w : system.reservations().waitingEntriesForStudent(session.studentId())) {
            Event e = system.catalog().findById(w.getEventId());
            waitingModel.addRow(new Object[]{e == null ? w.getEventId() : e.getTitle(), w.getEventId(),
                system.reservations().waitingPosition(session.studentId(), w.getEventId()),
                Ui.format(w.getQueuedAt())});
        }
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
        if (Ui.dialogs().confirm(this, "Cancel reservation",
                "Cancel reservation " + id + " for \"" + Ui.selectedCell(reservationTable, 1) + "\"?")) {
            Ui.dialogs().show(this, system.cancelReservation(id));
            onChanged.run();
        }
    }

    private void leaveSelected() {
        String eventId = Ui.selectedCell(waitingTable, 1);
        if (eventId == null) {
            Ui.dialogs().info(this, "Select a waiting-list place", "Please select a place in the waiting-list table first.");
            return;
        }
        if (Ui.dialogs().confirm(this, "Leave waiting list",
                "Leave the waiting list for \"" + Ui.selectedCell(waitingTable, 0) + "\"?")) {
            Ui.dialogs().show(this, system.leaveWaitingList(session.studentId(), eventId));
            onChanged.run();
        }
    }
}
