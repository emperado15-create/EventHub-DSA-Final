package eventhub.gui;

import eventhub.service.EventHubSystem;
import eventhub.storage.FileStorage;
import java.nio.file.Path;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Starts EventHub. Usage: java -cp out eventhub.gui.EventHubApp [dataFolder]
 * The data folder defaults to "data" in the current directory.
 */
public final class EventHubApp {
    private EventHubApp() { }

    public static void main(String[] args) {
        Path dataDir = Path.of(args.length > 0 ? args[0] : "data");
        SwingUtilities.invokeLater(() -> {
            useNimbus();
            EventHubSystem system = new EventHubSystem(dataDir);
            FileStorage.LoadReport report = system.load();
            MainFrame frame = new MainFrame(system, report.message());
            frame.setVisible(true);
            if (!report.loaded() && !report.message().startsWith("No saved data")) {
                Ui.dialogs().warn(frame, "Saved data not loaded", report.message());
            }
        });
    }

    private static void useNimbus() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
        } catch (Exception ignored) {
            // the default look and feel is fine
        }
    }
}
