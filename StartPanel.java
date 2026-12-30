package eventhub.gui;

import eventhub.model.Student;
import eventhub.service.EventHubSystem;
import eventhub.service.Result;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/** First screen: continue as a student (ID and name) or as the organizer. */
public class StartPanel extends JPanel {
    private final EventHubSystem system;
    private final Consumer<Session> onSession;
    private final JTextField idField = new JTextField(16);
    private final JTextField nameField = new JTextField(16);
    private final JLabel dataNote = Ui.muted(" ");

    public StartPanel(EventHubSystem system, Consumer<Session> onSession) {
        this.system = system;
        this.onSession = onSession;
        setLayout(new BorderLayout());
        setBackground(Ui.PRIMARY_LIGHT);

        JLabel title = new JLabel("EventHub", SwingConstants.CENTER);
        title.setFont(Ui.TITLE.deriveFont(38f));
        title.setForeground(Ui.PRIMARY);
        JLabel subtitle = new JLabel("Campus Event Reservation System", SwingConstants.CENTER);
        subtitle.setFont(Ui.HEADING);
        subtitle.setForeground(Ui.MUTED);
        JPanel heading = new JPanel(new GridLayout(2, 1, 0, 4));
        heading.setOpaque(false);
        heading.setBorder(BorderFactory.createEmptyBorder(40, 10, 20, 10));
        heading.add(title);
        heading.add(subtitle);
        add(heading, BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(1, 2, 24, 0));
        cards.setOpaque(false);
        cards.add(studentCard());
        cards.add(organizerCard());
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(cards);
        add(center, BorderLayout.CENTER);

        dataNote.setHorizontalAlignment(SwingConstants.CENTER);
        dataNote.setBorder(Ui.padding(12));
        dataNote.setName("dataNote");
        add(dataNote, BorderLayout.SOUTH);
    }

    private JPanel studentCard() {
        idField.setName("studentIdField");
        nameField.setName("studentNameField");
        JButton go = Ui.button("Continue as student", this::studentContinue);
        go.setName("studentButton");
        nameField.addActionListener(e -> go.doClick());

        JPanel card = card("I am a student");
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.gridx = 0;
        c.gridy = 1;
        c.anchor = GridBagConstraints.WEST;
        card.add(new JLabel("Student ID"), c);
        c.gridx = 1;
        card.add(idField, c);
        c.gridx = 0;
        c.gridy = 2;
        card.add(new JLabel("Full name"), c);
        c.gridx = 1;
        card.add(nameField, c);
        c.gridx = 0;
        c.gridy = 3;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        card.add(go, c);
        c.gridy = 4;
        card.add(Ui.muted("First time? Your ID and name are registered automatically."), c);
        return card;
    }

    private JPanel organizerCard() {
        JButton go = Ui.button("Continue as organizer", () -> onSession.accept(Session.organizer()));
        go.setName("organizerButton");
        JPanel card = card("I am an event organizer");
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.gridx = 0;
        c.gridy = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        card.add(Ui.muted("Create and manage events, set capacities,"), c);
        c.gridy = 2;
        card.add(Ui.muted("and view reservations and waiting lists."), c);
        c.gridy = 3;
        card.add(go, c);
        return card;
    }

    private static JPanel card(String heading) {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Ui.PRIMARY, 1), Ui.padding(18)));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.insets = new Insets(0, 6, 10, 6);
        c.anchor = GridBagConstraints.WEST;
        card.add(Ui.heading(heading), c);
        return card;
    }

    private void studentContinue() {
        Result result = system.signIn(idField.getText(), nameField.getText());
        if (!result.isSuccess()) {
            Ui.dialogs().show(this, result);
            return;
        }
        if (result.code() == Result.Code.CREATED) {
            Ui.dialogs().show(this, result);
        }
        Student student = system.reservations().findStudent(idField.getText());
        onSession.accept(Session.student(student.studentId(), student.name()));
    }

    public void reset() {
        idField.setText("");
        nameField.setText("");
    }

    public void setDataNote(String text) {
        dataNote.setText(text);
    }
}
