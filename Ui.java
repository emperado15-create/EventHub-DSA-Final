package eventhub.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableModel;

/** Shared look, formatting and small helpers for all screens. */
public final class Ui {
    private Ui() { }

    public static final Color PRIMARY = new Color(0x1F4E79);
    public static final Color PRIMARY_LIGHT = new Color(0xDCE9F5);
    public static final Color ACCENT = new Color(0xB8860B);
    public static final Color OK_GREEN = new Color(0x2E7D32);
    public static final Color WARN_RED = new Color(0xB71C1C);
    public static final Color MUTED = new Color(0x555555);

    public static final Font BASE = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    public static final Font BOLD = BASE.deriveFont(Font.BOLD);
    public static final Font TITLE = BASE.deriveFont(Font.BOLD, 22f);
    public static final Font HEADING = BASE.deriveFont(Font.BOLD, 15f);

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static Dialogs dialogs = new SwingDialogs();

    public static Dialogs dialogs() { return dialogs; }

    /** Tests install a recording implementation here. */
    public static void setDialogs(Dialogs replacement) { dialogs = replacement; }

    public static String format(LocalDateTime time) {
        return time == null ? "" : DATE_TIME.format(time);
    }

    public static Date toDate(LocalDateTime time) {
        return Date.from(time.atZone(ZoneId.systemDefault()).toInstant());
    }

    public static LocalDateTime toLocal(Date date) {
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    /** "850 ns", "42 microseconds" or "3.1 ms". */
    public static String formatNanos(long nanos) {
        if (nanos < 1_000) return nanos + " ns";
        if (nanos < 1_000_000) return String.format("%.1f \u00b5s", nanos / 1_000.0);
        return String.format("%.2f ms", nanos / 1_000_000.0);
    }

    public static Border padding(int all) {
        return BorderFactory.createEmptyBorder(all, all, all, all);
    }

    public static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(HEADING);
        label.setForeground(PRIMARY);
        return label;
    }

    public static JLabel muted(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(MUTED);
        return label;
    }

    public static JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.setFont(BOLD);
        b.addActionListener(e -> guarded(b, action));
        return b;
    }

    /** Runs a UI action; an unexpected failure becomes a message instead of a crash or a frozen screen. */
    public static void guarded(Component parent, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            dialogs.error(parent, "Unexpected problem",
                    "Something went wrong: " + ex.getClass().getSimpleName()
                    + (ex.getMessage() == null ? "" : " - " + ex.getMessage())
                    + "\nYour saved data was not changed by this action.");
        }
    }

    /** Read-only table model (cells cannot be edited). */
    public static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    /** Standard look of every table. Row order is exactly the order of the model (no automatic sorting). */
    public static void style(JTable table) {
        table.setFont(BASE);
        table.setRowHeight(24);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setFont(BOLD);
        table.getTableHeader().setReorderingAllowed(false);
    }

    /** Value of a text cell in the selected row, or null when nothing is selected. */
    public static String selectedCell(JTable table, int column) {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }
        Object value = table.getModel().getValueAt(row, column);
        return value == null ? null : value.toString();
    }

    /** Small selectable item for combo boxes. */
    public static final class Item<T> {
        public final String label;
        public final T value;

        public Item(String label, T value) {
            this.label = label;
            this.value = value;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
