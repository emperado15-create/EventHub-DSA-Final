package eventhub.test;

import eventhub.gui.Dialogs;
import eventhub.gui.EventBrowserPanel;
import eventhub.gui.EventFormPanel;
import eventhub.gui.AppRoot;
import eventhub.gui.Ui;
import eventhub.model.Event;
import eventhub.model.EventStatus;
import eventhub.service.EventHubSystem;
import eventhub.service.Result;
import eventhub.service.SampleData;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * GUI smoke tests. They build the real screens, press the real buttons and read the real tables, but every
 * pop-up goes to a recording stand-in so nothing blocks. Works with or without a display.
 * Run: java -cp out eventhub.test.GuiTestsMain
 */
public final class GuiTestsMain {
    private GuiTestsMain() { }

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 20, 9, 0);

    /** Records what the user would have seen and answers questions automatically. */
    static final class Recorder implements Dialogs {
        final List<String> log = new ArrayList<>();
        boolean confirmAnswer = true;
        Integer numberAnswer = null;

        @Override public void show(Component parent, Result r) {
            log.add((r.isWarning() ? "WARNING" : r.isSuccess() ? "INFO" : "ERROR") + " " + r.code() + ": " + r.message());
        }
        @Override public void info(Component parent, String title, String message) { log.add("INFO [" + title + "]: " + message); }
        @Override public void warn(Component parent, String title, String message) { log.add("WARNING [" + title + "]: " + message); }
        @Override public void error(Component parent, String title, String message) { log.add("ERROR [" + title + "]: " + message); }
        @Override public boolean confirm(Component parent, String title, String message) {
            log.add("CONFIRM [" + title + "]: " + message + " -> " + confirmAnswer);
            return confirmAnswer;
        }
        @Override public Integer askNumber(Component parent, String title, String message, int initial, int min, int max) {
            log.add("ASK [" + title + "] -> " + numberAnswer);
            return numberAnswer;
        }
        String last() { return log.isEmpty() ? "" : log.get(log.size() - 1); }
        void clear() { log.clear(); }
    }

    // ------------------------------------------------------------------ helpers
    private static String edt(Callable<String> body) throws Exception {
        String[] result = new String[1];
        Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                result[0] = body.call();
            } catch (Throwable t) {
                failure[0] = t;
            }
        });
        if (failure[0] instanceof AssertionError) throw (AssertionError) failure[0];
        if (failure[0] != null) throw new Exception(failure[0]);
        return result[0];
    }

    @SuppressWarnings("unchecked")
    private static <T extends Component> T find(Container root, Class<T> type, String name) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c) && (name == null || name.equals(c.getName()))) return (T) c;
            if (c instanceof Container) {
                T inner = find((Container) c, type, name);
                if (inner != null) return inner;
            }
        }
        return null;
    }

    private static <T extends Component> T need(Container root, Class<T> type, String name) {
        T c = find(root, type, name);
        if (c == null) throw new AssertionError("component not found: " + type.getSimpleName() + " '" + name + "'");
        return c;
    }

    private static void click(Container root, String buttonName) {
        JButton b = need(root, JButton.class, buttonName);
        Check.isTrue(b.isEnabled(), "button '" + buttonName + "' is disabled");
        b.doClick();
    }

    private static void choose(JComboBox<?> box, String labelStart) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (box.getItemAt(i).toString().startsWith(labelStart)) {
                box.setSelectedIndex(i);
                return;
            }
        }
        throw new AssertionError("no combo item starting with '" + labelStart + "'");
    }

    private static void selectRowWithId(JTable t, String id) {
        for (int r = 0; r < t.getRowCount(); r++) {
            if (id.equals(String.valueOf(t.getValueAt(r, 0)))) {
                t.setRowSelectionInterval(r, r);
                return;
            }
        }
        throw new AssertionError("no row with id " + id);
    }

    private static String cell(JTable t, String id, int column) {
        for (int r = 0; r < t.getRowCount(); r++) {
            if (id.equals(String.valueOf(t.getValueAt(r, 0)))) return String.valueOf(t.getValueAt(r, column));
        }
        throw new AssertionError("no row with id " + id);
    }

    private static List<String> ids(JTable t) {
        List<String> out = new ArrayList<>();
        for (int r = 0; r < t.getRowCount(); r++) out.add(String.valueOf(t.getValueAt(r, 0)));
        return out;
    }

    private static Path tempDir;

    private static EventHubSystem freshSystem() throws Exception {
        tempDir = Files.createTempDirectory("eventhub-gui");
        EventHubSystem s = new EventHubSystem(tempDir);
        SampleData.populate(s);
        SampleData.addDemoReservations(s);
        return s;
    }

    private static void cleanup() {
        if (tempDir == null) return;
        try (Stream<Path> walk = Files.walk(tempDir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (Exception ignored) { }
        tempDir = null;
    }

    private static void signInStudent(AppRoot frame, String id, String name) {
        need(frame, JTextField.class, "studentIdField").setText(id);
        need(frame, JTextField.class, "studentNameField").setText(name);
        click(frame, "studentButton");
    }

    private interface GuiBody {
        String run(EventHubSystem system, Recorder rec) throws Exception;
    }

    private static void guiTest(TestRunner t, String id, String input, String expected, GuiBody body) {
        t.test(id, "GUI", "TC-12", input, expected, () -> {
            Recorder rec = new Recorder();
            Ui.setDialogs(rec);
            try {
                EventHubSystem system = freshSystem();
                return edt(() -> {
                    try {
                        return body.run(system, rec);
                    } catch (AssertionError | RuntimeException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
            } finally {
                cleanup();
            }
        });
    }

    // ------------------------------------------------------------------ tests
    public static void main(String[] args) throws Exception {
        // The screens are lightweight Swing components, so they run (and are tested) with or without a display.
        // Only the two thin window wrappers (MainFrame, EventFormDialog) need a real display and are not covered here.
        System.setProperty("java.awt.headless", GraphicsEnvironment.isHeadless() ? "true" : "false");
        TestRunner t = new TestRunner();

        guiTest(t, "GUI-01", "Start screen: organizer, switch user, blank student, new student, existing ID with another name",
                "Correct workspace per role; invalid sign-ins show an error and stay on the start screen", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "note");
            click(frame, "organizerButton");
            Check.isTrue(frame.workspace() != null, "organizer workspace");
            Check.equal(4, frame.workspace().tabs().getTabCount(), "organizer tabs");
            Check.equal("Organizer", need(frame, JLabel.class, "whoLabel").getText(), "who");
            click(frame, "switchUserButton");
            Check.isTrue(frame.workspace() == null, "back at start");

            signInStudent(frame, "", "");
            Check.isTrue(frame.workspace() == null, "blank rejected");
            Check.isTrue(rec.last().startsWith("ERROR INVALID_INPUT"), "blank error: " + rec.last());

            signInStudent(frame, "2026-0099", "New Student");
            Check.isTrue(frame.workspace() != null, "new student workspace");
            Check.equal(3, frame.workspace().tabs().getTabCount(), "student tabs");
            Check.isTrue(need(frame, JLabel.class, "whoLabel").getText().contains("New Student"), "who label");
            Check.isTrue(rec.log.stream().anyMatch(m -> m.startsWith("INFO CREATED")), "welcome shown");
            click(frame, "switchUserButton");

            signInStudent(frame, "2026-0001", "Someone Else");
            Check.isTrue(frame.workspace() == null, "name mismatch rejected");
            Check.isTrue(rec.last().startsWith("ERROR INVALID_INPUT"), "mismatch error: " + rec.last());
            signInStudent(frame, "2026-0001", "Ana Reyes");
            Check.isTrue(frame.workspace() != null, "existing student continues");
            return "organizer(4 tabs), student(3 tabs); blank and wrong-name sign-ins stayed on the start screen with an error";
        });

        guiTest(t, "GUI-02", "Student browses: all five search modes and the sort options",
                "Each mode returns the right events and names its technique; sorting and direction change the order", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            signInStudent(frame, "2026-0001", "Ana Reyes");
            JTable table = need(frame, JTable.class, "eventTable");
            JComboBox<?> mode = need(frame, JComboBox.class, "modeBox");
            JComboBox<?> sort = need(frame, JComboBox.class, "sortBox");
            JTextField search = need(frame, JTextField.class, "searchField");
            JLabel status = need(frame, JLabel.class, "statusLabel");
            Check.equal(8, table.getRowCount(), "all events");

            choose(mode, "Title contains"); search.setText("java"); click(frame, "searchButton");
            Check.equal("[EV-004]", ids(table).toString(), "contains");
            Check.isTrue(status.getText().startsWith("Linear search"), "method: " + status.getText());

            choose(mode, "Event ID"); search.setText("EV-003"); click(frame, "searchButton");
            Check.equal("[EV-003]", ids(table).toString(), "id");
            Check.isTrue(status.getText().startsWith("Hash table"), "method: " + status.getText());

            choose(mode, "Exact title"); search.setText("research writing seminar"); click(frame, "searchButton");
            Check.equal("[EV-003]", ids(table).toString(), "exact title");
            Check.isTrue(status.getText().startsWith("Binary search"), "method: " + status.getText());
            search.setText("research"); click(frame, "searchButton");
            Check.equal(0, table.getRowCount(), "partial title is not exact");

            choose(mode, "Title word starts with"); search.setText("");
            search.setText("da");   // live: no button press
            Check.equal("[EV-001, EV-007]", ids(table).stream().sorted().toList().toString(), "prefix live");
            Check.isTrue(status.getText().startsWith("Prefix tree"), "method: " + status.getText());
            search.setText("zzz");
            Check.equal(0, table.getRowCount(), "no match");

            choose(mode, "All events"); search.setText("");
            choose(sort, "Title");
            Check.equal("EV-002", ids(table).get(0), "title ascending first");
            need(frame, javax.swing.JCheckBox.class, "descending").doClick();
            Check.equal("EV-006", ids(table).get(0), "title descending first");
            need(frame, javax.swing.JCheckBox.class, "descending").doClick();
            choose(sort, "Start date (tree");
            Check.equal("[EV-008, EV-001, EV-002]", ids(table).subList(0, 3).toString(), "tree order");
            choose(sort, "Capacity");
            need(frame, javax.swing.JCheckBox.class, "descending").doClick();
            Check.equal("EV-006", ids(table).get(0), "capacity descending first");
            return "5 search modes verified (method names shown); title asc/desc, tree order and capacity desc orders verified";
        });

        guiTest(t, "GUI-03", "Student reserves, repeats, joins a full event's waiting list, leaves it, tries a closed event",
                "Confirmation, duplicate error, waiting position, leave (with confirm Yes/No), closed-event error", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            signInStudent(frame, "2026-0004", "Diego Lim");
            JTable table = need(frame, JTable.class, "eventTable");
            Check.isTrue(!need(frame, JButton.class, "reserveButton").isEnabled(), "disabled without selection");

            selectRowWithId(table, "EV-003");
            rec.clear(); click(frame, "reserveButton");
            Check.isTrue(rec.last().startsWith("INFO CONFIRMED"), "confirmed: " + rec.last());
            Check.equal("Reserved", cell(table, "EV-003", 7), "your status");
            Check.isTrue(need(frame, JTextArea.class, "detailsArea").getText().contains("Reserved 1"), "details updated");
            selectRowWithId(table, "EV-003");
            rec.clear(); click(frame, "reserveButton");
            Check.isTrue(rec.last().startsWith("ERROR DUPLICATE_RESERVATION"), "duplicate: " + rec.last());

            selectRowWithId(table, "EV-002");   // full: 2 active + 1 waiting
            rec.clear(); click(frame, "reserveButton");
            Check.isTrue(rec.last().startsWith("INFO WAITLISTED") && rec.last().contains("number 2"), "waitlisted: " + rec.last());
            Check.equal("Waiting #2", cell(table, "EV-002", 7), "waiting status");
            selectRowWithId(table, "EV-002");
            rec.confirmAnswer = false; click(frame, "leaveButton");
            Check.equal("Waiting #2", cell(table, "EV-002", 7), "declined leave keeps place");
            selectRowWithId(table, "EV-002");
            rec.confirmAnswer = true; click(frame, "leaveButton");
            Check.equal("-", cell(table, "EV-002", 7), "left");

            selectRowWithId(table, "EV-008");   // closed
            rec.clear(); click(frame, "reserveButton");
            Check.isTrue(rec.last().startsWith("ERROR EVENT_UNAVAILABLE"), "closed: " + rec.last());
            Check.equal(0, system.reservations().checkConsistency().size(), "consistency");
            return "confirmed, duplicate rejected, waitlisted at #2, leave declined then accepted, closed event rejected";
        });

        guiTest(t, "GUI-04", "Student's My reservations tab: cancel (promotes the next student), cancel again, leave waiting list",
                "Tables show real data; promotion visible to the other student; second cancel is refused", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            signInStudent(frame, "2026-0001", "Ana Reyes");
            JTabbedPane tabs = frame.workspace().tabs();
            tabs.setSelectedIndex(1);
            JTable mine = need(frame, JTable.class, "reservationTable");
            Check.equal(2, mine.getRowCount(), "two reservations");
            Check.equal("ACTIVE", String.valueOf(mine.getValueAt(0, 4)), "status");
            mine.setRowSelectionInterval(0, 0);               // newest = EV-002 (full, 2026-0003 waiting)
            String cancelledId = String.valueOf(mine.getValueAt(0, 0));
            rec.clear(); click(frame, "cancelReservationButton");
            Check.isTrue(rec.log.get(0).startsWith("CONFIRM [Cancel reservation]"), "asked first: " + rec.log);
            Check.isTrue(rec.last().startsWith("INFO CANCELLATION_SUCCESS") && rec.last().contains("1 student(s) promoted"), "promotion: " + rec.last());
            Check.equal("CANCELLED", String.valueOf(mine.getValueAt(0, 4)), "table refreshed");
            Check.isTrue(system.reservations().hasActiveReservation("2026-0003", "EV-002"), "waiting student promoted");
            mine.setRowSelectionInterval(0, 0);
            rec.clear(); click(frame, "cancelReservationButton");
            Check.isTrue(rec.last().startsWith("INFO [Already cancelled]"), "refused: " + rec.last());
            Check.isTrue(!system.reservations().findReservationById(cancelledId).isActive(), "still cancelled");

            return "cancel asked for confirmation, promoted the waiting student, table refreshed, second cancel refused";
        });

        guiTest(t, "GUI-05", "Student on the waiting list: waiting table and leave from My reservations",
                "Waiting table shows the place; leaving removes it", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            signInStudent(frame, "2026-0003", "Carla Dizon");
            frame.workspace().tabs().setSelectedIndex(1);
            JTable waiting = need(frame, JTable.class, "waitingTable");
            Check.equal(1, waiting.getRowCount(), "one waiting place");
            Check.equal("EV-002", String.valueOf(waiting.getValueAt(0, 1)), "event");
            Check.equal("1", String.valueOf(waiting.getValueAt(0, 2)), "position");
            waiting.setRowSelectionInterval(0, 0);
            rec.clear(); click(frame, "leaveWaitingButton");
            Check.equal(0, waiting.getRowCount(), "removed from table");
            Check.equal(0, system.reservations().waitingPosition("2026-0003", "EV-002"), "removed from queue");
            return "waiting table showed EV-002 at place 1; leaving emptied it";
        });

        guiTest(t, "GUI-06", "Organizer: add (valid, duplicate ID, blank title), edit, change capacity below reservations",
                "Form validates through the service; list refreshes; warning shown for reduced capacity", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            click(frame, "organizerButton");
            EventBrowserPanel browser = need(frame, EventBrowserPanel.class, null);
            JTable table = need(frame, JTable.class, "eventTable");
            Check.equal(8, table.getRowCount(), "initial");
            Check.equal("1", cell(table, "EV-002", 7), "waiting count column");

            EventFormPanel add = EventFormPanel.forAdd((id, title, desc, start, cap) -> system.addEvent(id, title, desc, start, cap));
            add.fill("EV-100", "Robotics Expo", "Demo day", T0, 40);
            Check.isTrue(add.submit(), "valid add accepted");
            browser.refresh();
            Check.equal(9, table.getRowCount(), "event added");

            EventFormPanel dup = EventFormPanel.forAdd((id, title, desc, start, cap) -> system.addEvent(id, title, desc, start, cap));
            dup.fill("EV-100", "Another", "", T0, 5);
            Check.isTrue(!dup.submit(), "duplicate rejected");
            Check.isTrue(rec.last().startsWith("ERROR DUPLICATE_EVENT"), "dup msg: " + rec.last());
            dup.fill("EV-101", "   ", "", T0, 5);
            Check.isTrue(!dup.submit(), "blank title rejected");
            Check.isTrue(rec.last().startsWith("ERROR INVALID_INPUT"), "blank msg: " + rec.last());

            Event e4 = system.catalog().findById("EV-004");
            EventFormPanel edit = EventFormPanel.forEdit(e4, (ignored, title, desc, start, cap) ->
                    system.updateEventDetails("EV-004", title, desc, start));
            edit.fill("EV-004", "Java Bootcamp Advanced", "New description", e4.getStartDateTime().plusDays(1), e4.getCapacity());
            Check.isTrue(edit.submit(), "edit accepted");
            Check.equal("Java Bootcamp Advanced", system.catalog().findById("EV-004").getTitle(), "title changed");
            Check.equal("EV-004", system.catalog().findById("EV-004").getEventId(), "id unchanged");

            browser.refresh();
            selectRowWithId(table, "EV-002");          // capacity 2, 2 reserved
            rec.numberAnswer = 1; rec.clear();
            click(frame, "capacityButton");
            Check.isTrue(rec.last().startsWith("WARNING CAPACITY_BELOW_ACTIVE_WARNING"), "warning: " + rec.last());
            Check.equal(1, system.catalog().findById("EV-002").getCapacity(), "capacity changed");
            Check.equal(2, system.catalog().findById("EV-002").getActiveReservationCount(), "reservations kept");
            selectRowWithId(table, "EV-002");
            rec.numberAnswer = null; rec.clear();
            click(frame, "capacityButton");
            Check.equal(1, system.catalog().findById("EV-002").getCapacity(), "cancelled prompt changes nothing");
            return "added EV-100; duplicate and blank title rejected; edit changed title not ID; reduced capacity gave a warning and kept reservations";
        });

        guiTest(t, "GUI-07", "Organizer: close (declined, then accepted), student blocked, reopen, remove unused and in-use events",
                "Status toggles with confirmation; closed blocks students; in-use event cannot be removed", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            click(frame, "organizerButton");
            JTable table = need(frame, JTable.class, "eventTable");
            JButton toggle = need(frame, JButton.class, "toggleButton");
            selectRowWithId(table, "EV-005");
            rec.confirmAnswer = false; click(frame, "toggleButton");
            Check.equal("OPEN", cell(table, "EV-005", 6), "declined close");
            selectRowWithId(table, "EV-005");
            rec.confirmAnswer = true; click(frame, "toggleButton");
            Check.equal("CLOSED", cell(table, "EV-005", 6), "closed");
            selectRowWithId(table, "EV-005");
            Check.equal("Reopen event", toggle.getText(), "label");
            Check.equal(Result.Code.EVENT_UNAVAILABLE, system.requestReservation("2026-0005", "EV-005").code(), "student blocked");
            rec.clear(); click(frame, "toggleButton");
            Check.equal("OPEN", cell(table, "EV-005", 6), "reopened");

            selectRowWithId(table, "EV-007");
            rec.confirmAnswer = true; click(frame, "removeButton");
            Check.equal(7, table.getRowCount(), "unused event removed");
            selectRowWithId(table, "EV-001");
            rec.clear(); click(frame, "removeButton");
            Check.isTrue(rec.last().startsWith("ERROR EVENT_IN_USE"), "in use: " + rec.last());
            Check.equal(7, table.getRowCount(), "in-use event kept");
            Check.equal(0, system.reservations().checkConsistency().size(), "consistency");
            return "close declined/accepted, student blocked, reopened; EV-007 removed; EV-001 (reserved) refused with EVENT_IN_USE";
        });

        guiTest(t, "GUI-08", "Organizer tabs: reservations and waiting list of EV-002, cancel for a student, activity stack, monitor, consistency check",
                "Tables show real records; cancelling promotes the waiting student; activity is newest first; monitor numbers match the services", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            click(frame, "organizerButton");
            JTabbedPane tabs = frame.workspace().tabs();
            tabs.setSelectedIndex(1);
            JComboBox<?> box = need(frame, JComboBox.class, "reservationEventBox");
            choose(box, "EV-002");
            JTable records = need(frame, JTable.class, "organizerReservationTable");
            JTable waiting = need(frame, JTable.class, "organizerWaitingTable");
            Check.equal(2, records.getRowCount(), "records");
            Check.equal(1, waiting.getRowCount(), "waiting");
            Check.equal("2026-0003", String.valueOf(waiting.getValueAt(0, 1)), "waiting student");
            records.setRowSelectionInterval(0, 0);
            rec.clear(); click(frame, "organizerCancelButton");
            Check.isTrue(rec.last().startsWith("INFO CANCELLATION_SUCCESS"), "cancel: " + rec.last());
            Check.equal(0, waiting.getRowCount(), "waiting list emptied by promotion");
            Check.equal(3, records.getRowCount(), "records now include the promoted reservation");

            tabs.setSelectedIndex(2);
            JTable activity = need(frame, JTable.class, "activityTable");
            Check.equal("PROMOTED", String.valueOf(activity.getValueAt(0, 1)), "newest action first");
            Check.equal("CANCELLED", String.valueOf(activity.getValueAt(1, 1)), "then the cancel");
            Check.equal(system.reservations().recentActions(100).size(), activity.getRowCount(), "row count");

            tabs.setSelectedIndex(3);
            JTable monitor = need(frame, JTable.class, "monitorTable");
            Check.equal(String.valueOf(system.catalog().eventCount()), String.valueOf(monitor.getValueAt(0, 2)), "events stored");
            rec.clear(); click(frame, "checkButton");
            Check.isTrue(rec.last().startsWith("INFO [Consistency check]"), "check result: " + rec.last());
            Check.equal("All structures are consistent.", need(frame, JLabel.class, "checkLabel").getText(), "label");
            return "EV-002 showed 2 records and 1 waiting; cancel promoted the waiter; activity newest-first PROMOTED, CANCELLED; monitor and consistency check agree with the services";
        });

        guiTest(t, "GUI-09", "Reserve through the GUI, then start a brand-new system from the same data folder",
                "The reservation made in the GUI is on disk and restored", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            signInStudent(frame, "2026-0005", "Ella Cruz");
            selectRowWithId(need(frame, JTable.class, "eventTable"), "EV-006");
            click(frame, "reserveButton");
            Check.isTrue(rec.last().startsWith("INFO CONFIRMED"), rec.last());
            EventHubSystem reloaded = new EventHubSystem(tempDir, LocalDateTime::now, false);
            Check.isTrue(reloaded.load().loaded(), "loaded");
            Check.isTrue(reloaded.reservations().hasActiveReservation("2026-0005", "EV-006"), "restored");
            Check.equal(0, reloaded.reservations().checkConsistency().size(), "consistency");
            return "reservation made in the GUI was present after loading the data folder into a new system";
        });

        guiTest(t, "GUI-11", "Event form: Save with an invalid value, Save with a valid value, press Cancel",
                "The form stays open after a rejected Save, closes after an accepted Save, and closes on Cancel", (system, rec) -> {
            int[] closed = {0};
            EventFormPanel form = EventFormPanel.forAdd((id, title, desc, start, cap) -> system.addEvent(id, title, desc, start, cap));
            form.setOnClose(() -> closed[0]++);
            form.fill("EV-200", "", "", T0, 10);
            click(form, "saveButton");
            Check.equal(0, closed[0], "stays open after rejected save");
            Check.isTrue(rec.last().startsWith("ERROR INVALID_INPUT"), rec.last());
            Check.equal(null, system.catalog().findById("EV-200"), "nothing saved");
            form.fill("EV-200", "Robotics Workshop", "", T0, 10);
            click(form, "saveButton");
            Check.equal(1, closed[0], "closes after accepted save");
            Check.isTrue(system.catalog().findById("EV-200") != null, "saved");
            click(form, "cancelButton");
            Check.equal(2, closed[0], "cancel closes");
            Check.equal(9, system.catalog().eventCount(), "cancel added nothing");
            return "rejected save kept the form open; accepted save closed it and stored the event; cancel closed without adding";
        });

        guiTest(t, "GUI-12", "Student opens My recent actions (sample data holds actions of two students)",
                "Only the student's own actions, newest first; organizer still sees everyone's", (system, rec) -> {
            AppRoot frame = new AppRoot(system, "");
            signInStudent(frame, "2026-0001", "Ana Reyes");
            frame.workspace().tabs().setSelectedIndex(2);
            JTable activity = need(frame, JTable.class, "activityTable");
            Check.equal(2, activity.getRowCount(), "own actions only");
            Check.equal("EV-002", String.valueOf(activity.getValueAt(0, 3)), "newest first");
            Check.equal("EV-001", String.valueOf(activity.getValueAt(1, 3)), "then older");
            for (int r = 0; r < activity.getRowCount(); r++) Check.equal("2026-0001", String.valueOf(activity.getValueAt(r, 4)), "student column");
            system.requestReservation("2026-0001", "EV-006");
            frame.workspace().refreshAll();
            Check.equal("EV-006", String.valueOf(activity.getValueAt(0, 3)), "new action on top");
            click(frame, "switchUserButton");
            click(frame, "organizerButton");
            frame.workspace().tabs().setSelectedIndex(2);
            Check.equal(5, need(frame, JTable.class, "activityTable").getRowCount(), "organizer sees all 5 actions");
            return "student saw only their own 2 actions (then 3 after a new reservation, newest first); organizer saw all 5";
        });

        t.test("GUI-10", "GUI", "-", "A screen action throws an unexpected exception", "Error message shown; no exception escapes", () -> {
            Recorder rec = new Recorder();
            Ui.setDialogs(rec);
            return edt(() -> {
                Ui.guarded(null, () -> { throw new IllegalStateException("simulated"); });
                Check.isTrue(rec.last().startsWith("ERROR [Unexpected problem]"), rec.last());
                return "message shown: " + rec.last().substring(0, 60) + "...";
            });
        });

        t.printSummary();
        t.writeCsv(Path.of("test-results", "gui-results.csv"));
        System.out.println("Detailed results written to test-results/gui-results.csv");
        System.exit(t.failures() == 0 ? 0 : 1);
    }
}
