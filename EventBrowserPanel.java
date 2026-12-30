package eventhub.gui;

import eventhub.model.Event;
import eventhub.model.EventStatus;
import eventhub.service.EventCatalogService.SortField;
import eventhub.service.EventHubSystem;
import eventhub.service.Result;
import eventhub.service.SearchMode;
import eventhub.service.SearchOutcome;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/**
 * Event list with search and sort controls. Students get reservation actions; the organizer gets
 * event-management actions. All searching and sorting is done by the services: this class only
 * passes the chosen options and shows the result.
 */
public class EventBrowserPanel extends JPanel {
    private final EventHubSystem system;
    private final Session session;
    private final Runnable onChanged;

    private final JComboBox<Ui.Item<SearchMode>> modeBox = new JComboBox<>();
    private final JTextField searchField = new JTextField(20);
    private final JComboBox<Ui.Item<SortField>> sortBox = new JComboBox<>();
    private final JCheckBox descending = new JCheckBox("Descending");
    private final JLabel statusLabel = Ui.muted(" ");
    private final DefaultTableModel model;
    private final JTable table;
    private final JTextArea details = new JTextArea(6, 40);

    private JButton reserveButton;
    private JButton leaveButton;
    private JButton editButton;
    private JButton capacityButton;
    private JButton toggleButton;
    private JButton removeButton;

    public EventBrowserPanel(EventHubSystem system, Session session, Runnable onChanged) {
        this.system = system;
        this.session = session;
        this.onChanged = onChanged;
        setLayout(new BorderLayout(8, 8));
        setBorder(Ui.padding(10));

        model = session.isStudent()
                ? Ui.readOnlyModel("ID", "Event", "Date & time", "Capacity", "Reserved", "Available", "Status", "Your status")
                : Ui.readOnlyModel("ID", "Event", "Date & time", "Capacity", "Reserved", "Available", "Status", "Waiting");
        table = new JTable(model);
        Ui.style(table);
        table.setName("eventTable");
        table.getColumnModel().getColumn(0).setPreferredWidth(70);
        table.getColumnModel().getColumn(1).setPreferredWidth(280);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateDetails();
                updateButtons();
            }
        });

        add(buildControls(), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(buildBottom(), BorderLayout.SOUTH);
        refresh();
    }

    // ------------------------------------------------------------------ layout

    private JPanel buildControls() {
        modeBox.setName("modeBox");
        modeBox.addItem(new Ui.Item<>("All events", SearchMode.ALL));
        modeBox.addItem(new Ui.Item<>("Title contains (linear search)", SearchMode.CONTAINS));
        modeBox.addItem(new Ui.Item<>("Event ID (hash table)", SearchMode.EVENT_ID));
        modeBox.addItem(new Ui.Item<>("Exact title (binary search)", SearchMode.EXACT_TITLE));
        modeBox.addItem(new Ui.Item<>("Title word starts with (prefix tree)", SearchMode.TITLE_WORD_PREFIX));
        modeBox.addActionListener(e -> Ui.guarded(this, this::refresh));

        searchField.setName("searchField");
        searchField.addActionListener(e -> Ui.guarded(this, this::refresh));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            private void typed() {
                if (selectedMode() == SearchMode.TITLE_WORD_PREFIX) {   // autocomplete: results follow every keystroke
                    Ui.guarded(EventBrowserPanel.this, EventBrowserPanel.this::refresh);
                }
            }
            @Override public void insertUpdate(DocumentEvent e) { typed(); }
            @Override public void removeUpdate(DocumentEvent e) { typed(); }
            @Override public void changedUpdate(DocumentEvent e) { typed(); }
        });
        JButton searchButton = Ui.button("Search", this::refresh);
        searchButton.setName("searchButton");

        sortBox.setName("sortBox");
        sortBox.addItem(new Ui.Item<>("Added order (no sorting)", null));
        sortBox.addItem(new Ui.Item<>("Title (merge sort)", SortField.TITLE));
        sortBox.addItem(new Ui.Item<>("Start date (merge sort)", SortField.START_DATE));
        sortBox.addItem(new Ui.Item<>("Start date (tree traversal)", SortField.DATE_TREE));
        sortBox.addItem(new Ui.Item<>("Capacity (merge sort)", SortField.CAPACITY));
        sortBox.addItem(new Ui.Item<>("Available places (merge sort)", SortField.AVAILABLE_SLOTS));
        sortBox.addActionListener(e -> Ui.guarded(this, this::refresh));
        descending.setName("descending");
        descending.addActionListener(e -> Ui.guarded(this, this::refresh));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row1.add(new JLabel("Search:"));
        row1.add(modeBox);
        row1.add(searchField);
        row1.add(searchButton);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row2.add(new JLabel("Sort by:"));
        row2.add(sortBox);
        row2.add(descending);
        statusLabel.setName("statusLabel");
        row2.add(statusLabel);

        JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.add(row1);
        controls.add(row2);
        return controls;
    }

    private JPanel buildBottom() {
        details.setName("detailsArea");
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setFont(Ui.BASE);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        if (session.isStudent()) {
            reserveButton = named(Ui.button("Reserve / join waiting list", this::reserve), "reserveButton");
            leaveButton = named(Ui.button("Leave waiting list", this::leaveWaitingList), "leaveButton");
            buttons.add(reserveButton);
            buttons.add(leaveButton);
        } else {
            JButton addButton = named(Ui.button("Add event", this::addEvent), "addButton");
            editButton = named(Ui.button("Edit details", this::editEvent), "editButton");
            capacityButton = named(Ui.button("Change capacity", this::changeCapacity), "capacityButton");
            toggleButton = named(Ui.button("Close event", this::toggleStatus), "toggleButton");
            removeButton = named(Ui.button("Remove event", this::removeEvent), "removeButton");
            buttons.add(addButton);
            buttons.add(editButton);
            buttons.add(capacityButton);
            buttons.add(toggleButton);
            buttons.add(removeButton);
        }
        JPanel bottom = new JPanel(new BorderLayout(4, 4));
        bottom.add(new JScrollPane(details), BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.SOUTH);
        updateButtons();
        return bottom;
    }

    private static JButton named(JButton button, String name) {
        button.setName(name);
        return button;
    }

    // ------------------------------------------------------------------ data

    /** Runs the query chosen in the controls and shows the result, keeping the selected event if it is still listed. */
    public void refresh() {
        String keep = selectedEventId();
        SearchOutcome outcome = system.catalog().query(selectedMode(), searchField.getText(), selectedSort(),
                !descending.isSelected());
        model.setRowCount(0);
        for (Event e : outcome.events()) {
            model.addRow(new Object[]{e.getEventId(), e.getTitle(), Ui.format(e.getStartDateTime()), e.getCapacity(),
                e.getActiveReservationCount(), e.availableSlots(), e.getStatus(), lastColumn(e)});
        }
        statusLabel.setText(outcome.method() + " \u2013 " + outcome.events().size() + " event(s) in "
                + Ui.formatNanos(outcome.nanos()));
        if (keep != null) {
            selectEvent(keep);
        }
        updateDetails();
        updateButtons();
    }

    private Object lastColumn(Event e) {
        if (session.isOrganizer()) {
            return system.reservations().waitingEntries(e.getEventId()).size();
        }
        if (system.reservations().hasActiveReservation(session.studentId(), e.getEventId())) {
            return "Reserved";
        }
        int position = system.reservations().waitingPosition(session.studentId(), e.getEventId());
        return position > 0 ? "Waiting #" + position : "-";
    }

    private SearchMode selectedMode() {
        @SuppressWarnings("unchecked")
        Ui.Item<SearchMode> item = (Ui.Item<SearchMode>) modeBox.getSelectedItem();
        return item == null ? SearchMode.ALL : item.value;
    }

    private SortField selectedSort() {
        @SuppressWarnings("unchecked")
        Ui.Item<SortField> item = (Ui.Item<SortField>) sortBox.getSelectedItem();
        return item == null ? null : item.value;
    }

    public String selectedEventId() {
        return Ui.selectedCell(table, 0);
    }

    public void selectEvent(String eventId) {
        for (int row = 0; row < model.getRowCount(); row++) {
            if (eventId.equals(model.getValueAt(row, 0))) {
                table.setRowSelectionInterval(row, row);
                return;
            }
        }
    }

    private Event selectedEvent() {
        String id = selectedEventId();
        return id == null ? null : system.catalog().findById(id);
    }

    private void updateDetails() {
        Event e = selectedEvent();
        if (e == null) {
            details.setText("Select an event to see its details.");
            return;
        }
        int waiting = system.reservations().waitingEntries(e.getEventId()).size();
        details.setText(e.getTitle() + "  (" + e.getEventId() + ")\n"
                + "When: " + Ui.format(e.getStartDateTime()) + "\n"
                + "Capacity " + e.getCapacity() + "   Reserved " + e.getActiveReservationCount()
                + "   Available " + e.availableSlots() + "   Status " + e.getStatus()
                + "   Waiting students " + waiting + "\n"
                + (e.getDescription().isEmpty() ? "" : e.getDescription()));
        details.setCaretPosition(0);
    }

    private void updateButtons() {
        if (reserveButton == null && toggleButton == null) {
            return;     // buttons are not built yet
        }
        Event e = selectedEvent();
        boolean has = e != null;
        if (session.isStudent()) {
            reserveButton.setEnabled(has);
            leaveButton.setEnabled(has && system.reservations().waitingPosition(session.studentId(), e.getEventId()) > 0);
        } else {
            editButton.setEnabled(has);
            capacityButton.setEnabled(has);
            toggleButton.setEnabled(has);
            removeButton.setEnabled(has);
            toggleButton.setText(has && e.getStatus() == EventStatus.CLOSED ? "Reopen event" : "Close event");
        }
    }

    // ------------------------------------------------------------------ actions

    private Event requireSelection() {
        Event e = selectedEvent();
        if (e == null) {
            Ui.dialogs().info(this, "Select an event", "Please select an event in the table first.");
        }
        return e;
    }

    private void finish(Result result) {
        Ui.dialogs().show(this, result);
        onChanged.run();
    }

    private void reserve() {
        Event e = requireSelection();
        if (e != null) {
            finish(system.requestReservation(session.studentId(), e.getEventId()));
        }
    }

    private void leaveWaitingList() {
        Event e = requireSelection();
        if (e != null && Ui.dialogs().confirm(this, "Leave waiting list",
                "Leave the waiting list for \"" + e.getTitle() + "\"?")) {
            finish(system.leaveWaitingList(session.studentId(), e.getEventId()));
        }
    }

    private void addEvent() {
        EventFormDialog.show(this, "Add event", EventFormPanel.forAdd((id, title, description, start, capacity) ->
                system.addEvent(id, title, description, start, capacity)));
        onChanged.run();
    }

    private void editEvent() {
        Event e = requireSelection();
        if (e != null) {
            String id = e.getEventId();
            EventFormDialog.show(this, "Edit event details", EventFormPanel.forEdit(e,
                    (ignoredId, title, description, start, capacity) ->
                            system.updateEventDetails(id, title, description, start)));
            onChanged.run();
        }
    }

    private void changeCapacity() {
        Event e = requireSelection();
        if (e == null) {
            return;
        }
        Integer value = Ui.dialogs().askNumber(this, "Change capacity",
                "New capacity for \"" + e.getTitle() + "\" (currently " + e.getCapacity() + ", "
                + e.getActiveReservationCount() + " reserved):", e.getCapacity(), 1, 100000);
        if (value != null) {
            finish(system.updateCapacity(e.getEventId(), value));
        }
    }

    private void toggleStatus() {
        Event e = requireSelection();
        if (e == null) {
            return;
        }
        if (e.getStatus() == EventStatus.CLOSED) {
            finish(system.setEventStatus(e.getEventId(), EventStatus.OPEN));
        } else if (Ui.dialogs().confirm(this, "Close event",
                "Close \"" + e.getTitle() + "\"? Students will not be able to reserve until it is reopened.")) {
            finish(system.setEventStatus(e.getEventId(), EventStatus.CLOSED));
        }
    }

    private void removeEvent() {
        Event e = requireSelection();
        if (e != null && Ui.dialogs().confirm(this, "Remove event",
                "Remove \"" + e.getTitle() + "\" permanently? This cannot be undone.")) {
            finish(system.removeEvent(e.getEventId()));
        }
    }
}
