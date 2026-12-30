package eventhub.gui;

import eventhub.ds.DynamicArray;
import eventhub.service.EventHubSystem;
import eventhub.service.StructureStats;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** Shows the live internal state of the custom data structures and can run the consistency check. */
public class MonitorPanel extends JPanel {
    private final EventHubSystem system;
    private final DefaultTableModel model = Ui.readOnlyModel("Data structure", "Property", "Value");
    private final JTable table = new JTable(model);
    private final JLabel checkLabel = Ui.muted("Consistency check not run yet.");

    public MonitorPanel(EventHubSystem system) {
        this.system = system;
        setLayout(new BorderLayout(8, 8));
        setBorder(Ui.padding(10));
        Ui.style(table);
        table.setName("monitorTable");
        table.getColumnModel().getColumn(0).setPreferredWidth(300);
        table.getColumnModel().getColumn(1).setPreferredWidth(220);

        JButton check = Ui.button("Run consistency check", this::runCheck);
        check.setName("checkButton");
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        bar.add(check);
        checkLabel.setName("checkLabel");
        bar.add(checkLabel);

        add(Ui.heading("Data-structure monitor (live values)"), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(bar, BorderLayout.SOUTH);
        refresh();
    }

    public void refresh() {
        StructureStats s = system.reservations().stats();
        model.setRowCount(0);
        row("Event catalog (resizable array)", "Events stored", s.eventArraySize());
        row("", "Current capacity", s.eventArrayCapacity());
        row("", "Times enlarged", s.eventArrayResizes());
        row("Event ID index (hash table)", "Entries", s.eventHashSize());
        row("", "Buckets", s.eventHashBuckets());
        row("", "Load factor", String.format("%.3f", s.eventHashLoadFactor()));
        row("", "Rehashes so far", s.eventHashRehashes());
        row("", "Longest chain", s.eventHashMaxChain());
        row("Date index (binary search tree)", "Events", s.treeSize());
        row("", "Height (levels)", s.treeHeight());
        row("Title word index (prefix tree)", "Nodes", s.trieNodes());
        row("", "Distinct words", s.trieWords());
        row("", "Word-event entries", s.trieEntries());
        row("Reservation records (linked list)", "Records", s.reservationRecords());
        row("Active reservation index (hash table)", "Active keys", s.activeKeys());
        row("", "Buckets", s.activeHashBuckets());
        row("", "Load factor", String.format("%.3f", s.activeHashLoadFactor()));
        row("", "Rehashes so far", s.activeHashRehashes());
        row("Recent actions (stack)", "Actions stored", s.actionStackSize());
        row("Registered students (hash table)", "Students", s.studentCount());
    }

    private void row(String structure, String property, Object value) {
        model.addRow(new Object[]{structure, property, value});
    }

    private void runCheck() {
        refresh();
        DynamicArray<String> problems = system.reservations().checkConsistency();
        if (problems.isEmpty()) {
            checkLabel.setForeground(Ui.OK_GREEN);
            checkLabel.setText("All structures are consistent.");
            Ui.dialogs().info(this, "Consistency check", "All structures agree with each other.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (String p : problems) {
                sb.append("- ").append(p).append('\n');
            }
            checkLabel.setForeground(Ui.WARN_RED);
            checkLabel.setText(problems.size() + " problem(s) found.");
            Ui.dialogs().error(this, "Consistency check", sb.toString());
        }
    }
}
