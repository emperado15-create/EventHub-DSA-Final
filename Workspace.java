package eventhub.gui;

import eventhub.service.EventHubSystem;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

/** Main screen after sign-in: a header and the tabs for the user's role. */
public class Workspace extends JPanel {
    private final JTabbedPane tabs = new JTabbedPane();
    private final List<Runnable> refreshers = new ArrayList<>();

    public Workspace(EventHubSystem system, Session session, Runnable onSwitchUser) {
        setLayout(new BorderLayout());

        JLabel who = new JLabel(session.isStudent()
                ? "Student: " + session.studentName() + " (" + session.studentId() + ")"
                : "Organizer");
        who.setForeground(Color.WHITE);
        who.setFont(Ui.BOLD);
        who.setName("whoLabel");
        JLabel brand = new JLabel("EventHub");
        brand.setForeground(Color.WHITE);
        brand.setFont(Ui.TITLE);
        JButton switchUser = Ui.button("Switch user", onSwitchUser);
        switchUser.setName("switchUserButton");
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(Ui.PRIMARY);
        header.setBorder(Ui.padding(8));
        header.add(brand, BorderLayout.WEST);
        header.add(who, BorderLayout.CENTER);
        header.add(switchUser, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        tabs.setFont(Ui.BOLD);
        tabs.setName("tabs");
        Runnable all = this::refreshAll;
        EventBrowserPanel browser = new EventBrowserPanel(system, session, all);
        if (session.isStudent()) {
            MyReservationsPanel mine = new MyReservationsPanel(system, session, all);
            ActivityPanel myActivity = new ActivityPanel(system, session);
            tabs.addTab("Browse events", browser);
            tabs.addTab("My reservations", mine);
            tabs.addTab("My recent actions", myActivity);
            refreshers.add(browser::refresh);
            refreshers.add(mine::refresh);
            refreshers.add(myActivity::refresh);
        } else {
            EventReservationsPanel reservations = new EventReservationsPanel(system, all);
            ActivityPanel activity = new ActivityPanel(system, session);
            MonitorPanel monitor = new MonitorPanel(system);
            tabs.addTab("Manage events", browser);
            tabs.addTab("Reservations & waiting lists", reservations);
            tabs.addTab("Recent activity", activity);
            tabs.addTab("Data-structure monitor", monitor);
            refreshers.add(browser::refresh);
            refreshers.add(reservations::refresh);
            refreshers.add(activity::refresh);
            refreshers.add(monitor::refresh);
        }
        // when a tab is opened, show fresh data
        tabs.addChangeListener(e -> {
            int i = tabs.getSelectedIndex();
            if (i >= 0 && i < refreshers.size()) {
                Ui.guarded(this, refreshers.get(i));
            }
        });
    }

    /** Refreshes every tab after any change. */
    public void refreshAll() {
        for (Runnable r : refreshers) {
            r.run();
        }
    }

    public JTabbedPane tabs() {
        return tabs;
    }
}
