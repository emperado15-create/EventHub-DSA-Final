package eventhub.gui;

import eventhub.service.EventHubSystem;
import java.awt.Dimension;
import javax.swing.JFrame;

/** The application window. All screen logic lives in {@link AppRoot}; this class only provides the window. */
public class MainFrame extends JFrame {
    private final AppRoot root;

    public MainFrame(EventHubSystem system, String dataNote) {
        super("EventHub \u2013 Campus Event Reservation System");
        root = new AppRoot(system, dataNote);
        setContentPane(root);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(980, 640));
        setSize(1120, 720);
        setLocationRelativeTo(null);
    }

    public AppRoot root() { return root; }
}
