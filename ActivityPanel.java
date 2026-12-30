package eventhub.gui;

import eventhub.ds.DynamicArray;
import eventhub.model.ReservationAction;
import eventhub.service.EventHubSystem;
import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/**
 * Recent reservation actions, newest first (read from the action stack). The organizer sees every action;
 * a student sees only their own.
 */
public class ActivityPanel extends JPanel {
    private static final int LIMIT = 100;
    private final EventHubSystem system;
    private final Session session;
    private final DefaultTableModel model = Ui.readOnlyModel("Time", "Action", "Reservation", "Event", "Student");
    private final JTable table = new JTable(model);

    public ActivityPanel(EventHubSystem system, Session session) {
        this.system = system;
        this.session = session;
        setLayout(new BorderLayout(8, 8));
        setBorder(Ui.padding(10));
        Ui.style(table);
        table.setName("activityTable");
        add(Ui.heading(session.isStudent()
                ? "My recent actions (newest on top, last " + LIMIT + " shown)"
                : "Recent reservation actions (stack: newest on top, last " + LIMIT + " shown)"), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        refresh();
    }

    public void refresh() {
        model.setRowCount(0);
        DynamicArray<ReservationAction> actions = session.isStudent()
                ? system.reservations().recentActionsForStudent(session.studentId(), LIMIT)
                : system.reservations().recentActions(LIMIT);
        for (ReservationAction a : actions) {
            model.addRow(new Object[]{Ui.format(a.timestamp()), a.type().name().replace("RESERVATION_", ""),
                a.reservationId(), a.eventId(), a.studentId()});
        }
    }
}
