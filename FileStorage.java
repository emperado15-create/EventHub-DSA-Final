package eventhub.storage;

import eventhub.model.ActionType;
import eventhub.model.Event;
import eventhub.model.EventStatus;
import eventhub.model.Reservation;
import eventhub.model.ReservationAction;
import eventhub.model.ReservationStatus;
import eventhub.model.Student;
import eventhub.model.WaitStatus;
import eventhub.model.WaitingListEntry;
import eventhub.service.EventCatalogService;
import eventhub.service.ReservationService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Local persistence in five CSV files inside one data folder:
 * events.csv, students.csv, reservations.csv, waiting.csv, actions.csv.
 * Active counts and the active-reservation index are rebuilt while loading, never stored,
 * so they cannot disagree with the reservation records. Loading is all-or-nothing:
 * the caller passes fresh services and discards them if the report says loading failed.
 */
public class FileStorage {
    public static final String EVENTS = "events.csv";
    public static final String STUDENTS = "students.csv";
    public static final String RESERVATIONS = "reservations.csv";
    public static final String WAITING = "waiting.csv";
    public static final String ACTIONS = "actions.csv";

    /** @param loaded true if saved data was found and restored */
    public record LoadReport(boolean loaded, String message) { }

    private static final String[] FILES = {EVENTS, STUDENTS, RESERVATIONS, WAITING, ACTIONS};

    private final Path dir;

    public FileStorage(Path dir) {
        this.dir = dir;
    }

    /** True if at least one of the five data files exists in the data folder. */
    public boolean hasSavedData() {
        for (String name : FILES) {
            if (Files.exists(dir.resolve(name))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Copies the existing data files into a new "backup-yyyyMMdd-HHmmss" folder inside the data folder, so a later
     * save can never destroy data that could not be loaded. Returns the backup folder.
     */
    public Path backupExistingFiles() throws IOException {
        String stamp = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path backup = dir.resolve("backup-" + stamp);
        int suffix = 1;
        while (Files.exists(backup)) {
            backup = dir.resolve("backup-" + stamp + "-" + suffix++);
        }
        Files.createDirectories(backup);
        for (String name : FILES) {
            Path source = dir.resolve(name);
            if (Files.exists(source)) {
                Files.copy(source, backup.resolve(name));
            }
        }
        return backup;
    }

    public Path directory() { return dir; }

    // ------------------------------------------------------------------ save

    public void save(EventCatalogService catalog, ReservationService reservations) throws IOException {
        Files.createDirectories(dir);

        StringBuilder events = new StringBuilder(Csv.line("eventId", "title", "description",
                "startDateTime", "capacity", "status"));
        StringBuilder waiting = new StringBuilder(Csv.line("entryId", "studentId", "eventId", "queuedAt", "status"));
        for (Event e : catalog.allEvents()) {
            events.append(Csv.line(e.getEventId(), e.getTitle(), e.getDescription(),
                    e.getStartDateTime().toString(), String.valueOf(e.getCapacity()), e.getStatus().name()));
            for (WaitingListEntry w : e.getWaitQueue()) {           // front to rear = queue order
                waiting.append(Csv.line(w.getEntryId(), w.getStudentId(), w.getEventId(),
                        w.getQueuedAt().toString(), w.getStatus().name()));
            }
        }

        StringBuilder students = new StringBuilder(Csv.line("studentId", "name"));
        for (Student s : reservations.allStudents()) {
            students.append(Csv.line(s.studentId(), s.name()));
        }

        StringBuilder records = new StringBuilder(Csv.line("reservationId", "studentId", "eventId",
                "createdAt", "status"));
        for (Reservation r : reservations.reservationsOldestFirst()) {
            records.append(Csv.line(r.getReservationId(), r.getStudentId(), r.getEventId(),
                    r.getCreatedAt().toString(), r.getStatus().name()));
        }

        StringBuilder actions = new StringBuilder(Csv.line("type", "reservationId", "eventId",
                "studentId", "timestamp"));
        for (ReservationAction a : reservations.actionsOldestFirst()) {
            actions.append(Csv.line(a.type().name(), a.reservationId(), a.eventId(),
                    a.studentId(), a.timestamp().toString()));
        }

        write(EVENTS, events);
        write(STUDENTS, students);
        write(RESERVATIONS, records);
        write(WAITING, waiting);
        write(ACTIONS, actions);
    }

    private void write(String name, StringBuilder content) throws IOException {
        Path target = dir.resolve(name);
        Path temp = dir.resolve(name + ".tmp");
        Files.writeString(temp, content.toString(), StandardCharsets.UTF_8);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    // ------------------------------------------------------------------ load

    /** Loads saved data into the given (fresh, empty) services. */
    public LoadReport load(EventCatalogService catalog, ReservationService reservations) {
        if (!hasSavedData()) {
            return new LoadReport(false, "No saved data found in \"" + dir + "\". Starting with empty data.");
        }
        String current = EVENTS;
        try {
            for (String[] f : rows(EVENTS, 6)) {
                Event e = new Event(f[0], f[1], f[2], LocalDateTime.parse(f[3]), Integer.parseInt(f[4]));
                e.setStatus(EventStatus.valueOf(f[5]));
                if (!catalog.register(e).isSuccess()) {
                    throw new IllegalStateException("Duplicate event ID " + f[0] + ".");
                }
            }
            current = STUDENTS;
            for (String[] f : rows(STUDENTS, 2)) {
                reservations.restoreStudent(new Student(f[0], f[1]));
            }
            current = RESERVATIONS;
            for (String[] f : rows(RESERVATIONS, 5)) {
                reservations.restoreReservation(new Reservation(f[0], f[1], f[2],
                        LocalDateTime.parse(f[3]), ReservationStatus.valueOf(f[4])));
            }
            current = WAITING;
            for (String[] f : rows(WAITING, 5)) {
                reservations.restoreWaitingEntry(new WaitingListEntry(f[0], f[1], f[2],
                        LocalDateTime.parse(f[3]), WaitStatus.valueOf(f[4])));
            }
            current = ACTIONS;
            for (String[] f : rows(ACTIONS, 5)) {
                reservations.restoreAction(new ReservationAction(ActionType.valueOf(f[0]), f[1], f[2], f[3],
                        LocalDateTime.parse(f[4])));
            }
        } catch (IOException | RuntimeException ex) {
            return new LoadReport(false, "Saved data could not be loaded (" + current + ": "
                    + ex.getMessage() + "). Starting with empty data.");
        }
        return new LoadReport(true, "Saved data loaded from \"" + dir + "\".");
    }

    /** Reads one file, checks the header row exists, and requires every data row to have the expected column count. */
    private List<String[]> rows(String name, int columns) throws IOException {
        Path file = dir.resolve(name);
        if (!Files.exists(file)) {
            throw new IOException("file is missing");
        }
        List<String[]> all = Csv.parse(Files.readString(file, StandardCharsets.UTF_8));
        if (all.isEmpty()) {
            throw new IOException("file is empty");
        }
        all.remove(0); // header
        for (String[] row : all) {
            if (row.length != columns) {
                throw new IOException("a row has " + row.length + " columns instead of " + columns);
            }
        }
        return all;
    }
}
