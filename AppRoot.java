package eventhub.gui;

import eventhub.service.EventHubSystem;
import java.awt.CardLayout;
import javax.swing.JPanel;

/** The whole application screen: a start screen and, after sign-in, a workspace for the user's role. */
public class AppRoot extends JPanel {
    private static final String START = "start";
    private static final String WORKSPACE = "workspace";

    private final EventHubSystem system;
    private final CardLayout cards = new CardLayout();
    private final StartPanel start;
    private Workspace workspace;

    public AppRoot(EventHubSystem system, String dataNote) {
        this.system = system;
        setLayout(cards);
        start = new StartPanel(system, this::showWorkspace);
        start.setDataNote(dataNote);
        add(start, START);
    }

    public void showStart() {
        if (workspace != null) {
            remove(workspace);
            workspace = null;
        }
        start.reset();
        cards.show(this, START);
    }

    public void showWorkspace(Session session) {
        if (workspace != null) {
            remove(workspace);
        }
        workspace = new Workspace(system, session, this::showStart);
        add(workspace, WORKSPACE);
        cards.show(this, WORKSPACE);
        revalidate();
        repaint();
    }

    public StartPanel startPanel() { return start; }

    public Workspace workspace() { return workspace; }
}
