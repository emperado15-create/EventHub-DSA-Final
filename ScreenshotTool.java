package eventhub.test;

import eventhub.gui.AppRoot;
import eventhub.gui.EventFormPanel;
import eventhub.gui.Session;
import eventhub.service.EventHubSystem;
import eventhub.service.SampleData;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Renders the real application screens (filled with the sample data) to PNG files in docs/screenshots.
 * The panels are painted into an image, so this also works without a display. Run: java -cp out eventhub.test.ScreenshotTool
 */
public final class ScreenshotTool {
    private ScreenshotTool() { }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "docs/screenshots");
        Files.createDirectories(out);
        Path data = Files.createTempDirectory("eventhub-shots");
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
                EventHubSystem system = new EventHubSystem(data);
                SampleData.populate(system);
                SampleData.addDemoReservations(system);
                system.requestReservation("2026-0004", "EV-003");
                system.requestReservation("2026-0004", "EV-005");

                AppRoot root = new AppRoot(system, "Sample data loaded from the data folder.");
                shot(root, out, "01-start.png", 1120, 720);

                root.showWorkspace(Session.student("2026-0004", "Diego Lim"));
                shot(root, out, "02-student-browse-events.png", 1120, 720);
                find(root, JComboBox.class, "modeBox").setSelectedIndex(4);
                find(root, JTextField.class, "searchField").setText("da");
                shot(root, out, "03-student-prefix-search.png", 1120, 720);
                find(root, JTabbedPane.class, "tabs").setSelectedIndex(1);
                shot(root, out, "04-student-my-reservations.png", 1120, 720);

                root.showWorkspace(Session.organizer());
                find(root, JComboBox.class, "sortBox").setSelectedIndex(3);
                shot(root, out, "05-organizer-manage-events.png", 1120, 720);
                JTabbedPane tabs = find(root, JTabbedPane.class, "tabs");
                tabs.setSelectedIndex(1);
                JComboBox<?> box = find(root, JComboBox.class, "reservationEventBox");
                for (int i = 0; i < box.getItemCount(); i++) {
                    if (box.getItemAt(i).toString().startsWith("EV-002")) box.setSelectedIndex(i);
                }
                shot(root, out, "06-organizer-reservations-waiting-list.png", 1120, 720);
                tabs.setSelectedIndex(2);
                shot(root, out, "07-organizer-recent-activity.png", 1120, 720);
                tabs.setSelectedIndex(3);
                find(root, JButton.class, "checkButton");   // present
                shot(root, out, "08-organizer-data-structure-monitor.png", 1120, 720);

                EventFormPanel form = EventFormPanel.forAdd((id, title, desc, start, cap) -> system.addEvent(id, title, desc, start, cap));
                form.fill("EV-009", "Robotics Expo", "Demo day for student robotics projects.", LocalDateTime.of(2026, 12, 21, 10, 0), 40);
                shot(form, out, "09-organizer-add-event-form.png", 520, 330);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        System.out.println("Screenshots written to " + out.toAbsolutePath());
        System.exit(0);
    }

    private static void shot(Container c, Path dir, String name, int w, int h) throws Exception {
        c.setSize(w, h);
        attachTableHeaders(c);
        layoutTree(c);
        layoutTree(c);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        c.paint(g);
        g.dispose();
        ImageIO.write(img, "png", new File(dir.toFile(), name));
    }

    /** A real window does this when a table is shown (addNotify); off-screen painting has to do it by hand. */
    private static void attachTableHeaders(Component c) {
        if (c instanceof JTable && c.getParent() != null && c.getParent().getParent() instanceof javax.swing.JScrollPane) {
            ((javax.swing.JScrollPane) c.getParent().getParent()).setColumnHeaderView(((JTable) c).getTableHeader());
        }
        if (c instanceof Container) {
            for (Component child : ((Container) c).getComponents()) attachTableHeaders(child);
        }
    }

    private static void layoutTree(Component c) {
        if (c instanceof Container) {
            Container k = (Container) c;
            k.doLayout();
            for (Component child : k.getComponents()) layoutTree(child);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Component> T find(Container root, Class<T> type, String name) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c) && name.equals(c.getName())) return (T) c;
            if (c instanceof Container) {
                T inner = find((Container) c, type, name);
                if (inner != null) return inner;
            }
        }
        return null;
    }
}
