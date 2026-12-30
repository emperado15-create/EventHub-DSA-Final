package eventhub.test;

import eventhub.model.*;
import eventhub.service.*;
import eventhub.service.Result.Code;
import eventhub.storage.Csv;
import eventhub.storage.FileStorage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Tests of CSV persistence: save and reload, missing, partial or corrupted files, and failing disk writes. */
public final class PersistenceTests {
    private PersistenceTests() { }

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 20, 9, 0);

    private static EventHubSystem system(Path dir, boolean autoSave) {
        int[] tick = {0};
        return new EventHubSystem(dir, () -> T0.plusMinutes(tick[0]++), autoSave);
    }

    private static Path tempDir() throws IOException {
        return Files.createTempDirectory("eventhub-test");
    }

    private static void deleteTree(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // temp files only
        }
    }

    /** Deterministic text description of everything stored in the system. */
    private static String snapshot(EventHubSystem s) {
        StringBuilder sb = new StringBuilder();
        for (Event e : s.catalog().allEvents()) {
            sb.append("EVENT ").append(e.getEventId()).append('|').append(e.getTitle()).append('|')
              .append(e.getDescription()).append('|').append(e.getStartDateTime()).append('|')
              .append(e.getCapacity()).append('|').append(e.getStatus()).append('|')
              .append(e.getActiveReservationCount()).append('\n');
            for (WaitingListEntry w : e.getWaitQueue()) {
                sb.append("  WAIT ").append(w.getEntryId()).append('|').append(w.getStudentId()).append('|')
                  .append(w.getQueuedAt()).append('|').append(w.getStatus()).append('\n');
            }
        }
        for (Reservation r : s.reservations().reservationsOldestFirst()) {
            sb.append("RES ").append(r.getReservationId()).append('|').append(r.getStudentId()).append('|')
              .append(r.getEventId()).append('|').append(r.getCreatedAt()).append('|').append(r.getStatus()).append('\n');
        }
        for (ReservationAction a : s.reservations().actionsOldestFirst()) {
            sb.append("ACT ").append(a.type()).append('|').append(a.reservationId()).append('|')
              .append(a.eventId()).append('|').append(a.studentId()).append('|').append(a.timestamp()).append('\n');
        }
        TreeMap<String, String> students = new TreeMap<>();
        for (Student st : s.reservations().allStudents()) students.put(st.studentId(), st.name());
        sb.append("STUDENTS ").append(students).append('\n');
        StringBuilder chrono = new StringBuilder();
        for (Event e : s.catalog().eventsChronological()) chrono.append(e.getEventId()).append(' ');
        sb.append("CHRONO ").append(chrono);
        return sb.toString();
    }

    /** Builds a state with every kind of data: tricky text, closed event, cancelled waiting entry, promotion. */
    private static void buildState(EventHubSystem s) {
        s.addEvent("E1", "Talk, \"with\" quotes", "Line one\nLine two, with comma", T0.plusDays(2), 2);
        s.addEvent("E2", "Second", "", T0.plusDays(1), 1);
        s.addEvent("E3", "Closed one", "", T0.plusDays(3), 5);
        for (int i = 1; i <= 5; i++) s.signIn("S" + i, "Student " + i);
        s.requestReservation("S1", "E1");
        s.requestReservation("S2", "E1");
        s.requestReservation("S3", "E1");   // waits
        s.requestReservation("S4", "E1");   // waits, will leave
        s.requestReservation("S5", "E1");   // waits
        s.leaveWaitingList("S4", "E1");     // cancelled entry stays in the middle of the queue
        s.requestReservation("S1", "E2");
        s.requestReservation("S2", "E2");   // waits on E2
        Reservation first = s.reservations().reservationsForStudent("S1").get(1); // S1's E1 reservation (older)
        s.cancelReservation(first.getReservationId());  // S3 is promoted
        s.setEventStatus("E3", EventStatus.CLOSED);
    }

    public static void register(TestRunner t) {
        t.test("PS-01", "Persistence", "TC-23",
                "Build a rich state (quotes/commas/newline text, closed event, cancelled queue entry, promotion), save, restart, load",
                "Loaded system is identical: events, reservations, queue order incl. cancelled entry, actions, students, date index; consistent", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                buildState(a);
                Check.equal(0, a.reservations().checkConsistency().size(), "original consistent");
                String before = snapshot(a);

                EventHubSystem b = system(dir, false);
                FileStorage.LoadReport report = b.load();
                Check.isTrue(report.loaded(), "loaded: " + report.message());
                String after = snapshot(b);
                Check.equal(before, after, "snapshot");
                Check.equal(0, b.reservations().checkConsistency().size(), "loaded consistent");
                Event e1 = b.catalog().findById("E1");
                Check.equal(2, e1.getWaitQueue().size(), "raw queue keeps the cancelled entry");
                Check.equal(1, b.reservations().waitingPosition("S5", "E1"), "S5 position");
                Check.equal(Code.WAITLISTED, b.requestReservation("S4", "E2").code(), "S4 joins E2 queue after load");
                Check.equal(2, b.reservations().waitingPosition("S4", "E2"), "S4 position behind S2");
                return "snapshots identical (" + before.split("\n").length + " lines compared); loaded=" + report.loaded()
                        + "; queue order and cancelled entry preserved; consistency check passed";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-02", "Persistence", "TC-23",
                "After loading saved data, create a reservation and check the new IDs continue the sequence",
                "New reservation ID is one higher than the highest saved ID; no collision", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                buildState(a);
                int saved = a.reservations().reservationRecordCount();
                EventHubSystem b = system(dir, false);
                b.load();
                b.catalog().addEvent("E9", "New", "", T0.plusDays(9), 5);
                b.reservations().signIn("S9", "Nine");
                Result r = b.reservations().requestReservation("S9", "E9");
                Check.equal(Code.CONFIRMED, r.code(), "code");
                Matcher m = Pattern.compile("R-\\d{6}").matcher(r.message());
                Check.isTrue(m.find(), "id in message");
                Check.equal(String.format("R-%06d", saved + 1), m.group(), "next id");
                return "saved records=" + saved + "; new reservation id=" + m.group();
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-03", "Persistence", "-", "Load from a folder that has no saved data",
                "Not loaded; clear message; system starts empty and works", () -> {
            Path dir = tempDir().resolve("does-not-exist");
            EventHubSystem s = system(dir, false);
            FileStorage.LoadReport report = s.load();
            Check.isTrue(!report.loaded(), "loaded flag");
            Check.isTrue(report.message().startsWith("No saved data"), "message: " + report.message());
            Check.equal(0, s.catalog().eventCount(), "empty");
            Check.isTrue(s.catalog().addEvent("E1", "Works", "", T0, 3).isSuccess(), "usable");
            return "loaded=false; message=\"" + report.message() + "\"; empty system accepted a new event";
        });
        t.test("PS-04", "Persistence", "-", "events.csv has a non-numeric capacity (corrupted)",
                "Load fails with a message naming events.csv; empty structures; system usable", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                buildState(a);
                Path f = dir.resolve(FileStorage.EVENTS);
                String text = Files.readString(f, StandardCharsets.UTF_8);
                Files.writeString(f, text.replaceFirst("(?m),2,OPEN", ",abc,OPEN"), StandardCharsets.UTF_8);
                EventHubSystem b = system(dir, false);
                FileStorage.LoadReport report = b.load();
                Check.isTrue(!report.loaded(), "not loaded");
                Check.isTrue(report.message().contains("events.csv"), "mentions file: " + report.message());
                Check.equal(0, b.catalog().eventCount(), "empty events");
                Check.equal(0, b.reservations().reservationRecordCount(), "empty records");
                Check.isTrue(b.addEvent("N1", "New", "", T0, 3).isSuccess(), "usable");
                return "loaded=false; message=\"" + report.message() + "\"; system started empty and accepted a new event";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-05", "Persistence", "-", "reservations.csv refers to an event that is not in events.csv",
                "All-or-nothing: load fails and no event stays partially loaded", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                buildState(a);
                Path f = dir.resolve(FileStorage.RESERVATIONS);
                String text = Files.readString(f, StandardCharsets.UTF_8);
                Files.writeString(f, text.replaceFirst("(?m)(R-\\d{6},S\\d,)E1", "$1GHOST"), StandardCharsets.UTF_8);
                EventHubSystem b = system(dir, false);
                FileStorage.LoadReport report = b.load();
                Check.isTrue(!report.loaded(), "not loaded");
                Check.equal(0, b.catalog().eventCount(), "events discarded");
                Check.equal(0, b.reservations().stats().studentCount(), "students discarded");
                return "loaded=false; events and students loaded before the error were discarded; message=\"" + report.message() + "\"";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-06", "Persistence", "-", "One of the five data files (waiting.csv) is missing; a row with the wrong column count",
                "Both cases fail cleanly with an explanation", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                buildState(a);
                Files.delete(dir.resolve(FileStorage.WAITING));
                FileStorage.LoadReport r1 = system(dir, false).load();
                Check.isTrue(!r1.loaded() && r1.message().contains("waiting.csv"), "missing file: " + r1.message());
                a.save();
                Path st = dir.resolve(FileStorage.STUDENTS);
                Files.writeString(st, Files.readString(st, StandardCharsets.UTF_8) + "S77\n", StandardCharsets.UTF_8);
                FileStorage.LoadReport r2 = system(dir, false).load();
                Check.isTrue(!r2.loaded() && r2.message().contains("students.csv"), "bad row: " + r2.message());
                return "missing file -> \"" + r1.message() + "\"; bad column count -> \"" + r2.message() + "\"";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-07", "Persistence", "-", "Data folder path points to an existing regular file, so saving is impossible",
                "The reservation still succeeds in memory; the message carries a save warning; no exception", () -> {
            Path file = Files.createTempFile("eventhub-notadir", ".txt");
            try {
                EventHubSystem s = system(file, true);
                s.catalog().addEvent("E1", "T", "", T0, 3);
                s.reservations().signIn("S1", "One");
                Result r = s.requestReservation("S1", "E1");
                Check.equal(Code.CONFIRMED, r.code(), "code");
                Check.isTrue(r.message().contains("Warning"), "warning text: " + r.message());
                Check.isTrue(s.reservations().hasActiveReservation("S1", "E1"), "in memory");
                return "code=CONFIRMED, message ends with a save warning; reservation kept in memory";
            } finally {
                file.toFile().delete();
            }
        });
        t.test("PS-08", "Persistence", "-", "CSV writer/reader round trip of commas, quotes, newlines, empty and Unicode fields",
                "Every field is read back exactly as written", () -> {
            String[][] rows = {
                {"plain", "with,comma", "with \"quotes\"", ""},
                {"multi\nline", "caf\u00e9 \u2013 \u00f1", " leading space", "a,b,\"c\"\nd"},
                {"", "", "", ""},
            };
            StringBuilder sb = new StringBuilder();
            for (String[] r : rows) sb.append(Csv.line(r));
            List<String[]> parsed = Csv.parse(sb.toString());
            Check.equal(3, parsed.size(), "row count");
            for (int i = 0; i < rows.length; i++) {
                Check.equal(String.join("\u0001", rows[i]), String.join("\u0001", parsed.get(i)), "row " + i);
            }
            Check.throwsException(IllegalArgumentException.class, () -> Csv.parse("a,\"unterminated"), "unterminated quote");
            return "3 rows x 4 fields round-tripped exactly; unterminated quote rejected";
        });
        t.test("PS-10", "Persistence", "-", "events.csv is corrupted; load; then make a change and save",
                "Unreadable files are copied to a backup folder first; the later save cannot destroy them", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                buildState(a);
                Path events = dir.resolve(FileStorage.EVENTS);
                String corrupted = Files.readString(events, StandardCharsets.UTF_8).replaceFirst("(?m),2,OPEN", ",abc,OPEN");
                Files.writeString(events, corrupted, StandardCharsets.UTF_8);
                EventHubSystem b = system(dir, true);           // autosave ON: the next change will save
                FileStorage.LoadReport report = b.load();
                Check.isTrue(!report.loaded(), "not loaded");
                Check.isTrue(report.message().contains("backup-"), "message names the backup: " + report.message());
                Path backup = null;
                try (Stream<Path> list = Files.list(dir)) {
                    for (Path p : (Iterable<Path>) list::iterator) {
                        if (p.getFileName().toString().startsWith("backup-")) backup = p;
                    }
                }
                Check.isTrue(backup != null, "backup folder exists");
                Check.equal(corrupted, Files.readString(backup.resolve(FileStorage.EVENTS), StandardCharsets.UTF_8), "backup holds the corrupted original");
                Check.equal(5, (int) Files.list(backup).count(), "all five files copied");
                b.addEvent("N1", "New after failure", "", T0, 3);   // saves over the live files
                Check.equal(corrupted, Files.readString(backup.resolve(FileStorage.EVENTS), StandardCharsets.UTF_8), "backup untouched by the save");
                Check.isTrue(!Files.readString(events, StandardCharsets.UTF_8).equals(corrupted), "live file was replaced");
                return "backup folder created with 5 files identical to the unreadable originals; a later save changed only the live files";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-11", "Persistence", "-", "Only students.csv exists (events.csv missing)",
                "Treated as unreadable data (not 'no saved data'); backed up; empty start", () -> {
            Path dir = tempDir();
            try {
                Files.writeString(dir.resolve(FileStorage.STUDENTS), "studentId,name\nS1,One\n", StandardCharsets.UTF_8);
                EventHubSystem s = system(dir, false);
                FileStorage.LoadReport report = s.load();
                Check.isTrue(!report.loaded(), "not loaded");
                Check.isTrue(!report.message().startsWith("No saved data"), "message: " + report.message());
                Check.isTrue(report.message().contains("events.csv") && report.message().contains("backup-"), "message: " + report.message());
                return "message=\"" + report.message() + "\"";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-12", "Persistence", "-", "Sample-data generator pointed at a folder that already has saved data",
                "Refuses to overwrite without --force; writes into an empty folder", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                a.addEvent("KEEP", "Existing event", "", T0, 3);
                String before = Files.readString(dir.resolve(FileStorage.EVENTS), StandardCharsets.UTF_8);
                SampleData.main(new String[]{dir.toString()});
                Check.equal(before, Files.readString(dir.resolve(FileStorage.EVENTS), StandardCharsets.UTF_8), "unchanged without --force");
                Path empty = Files.createTempDirectory("eventhub-empty");
                try {
                    SampleData.main(new String[]{empty.toString()});
                    EventHubSystem b = system(empty, false);
                    Check.isTrue(b.load().loaded(), "sample loaded");
                    Check.equal(SampleData.EVENT_COUNT, b.catalog().eventCount(), "sample events");
                } finally {
                    deleteTree(empty);
                }
                return "existing data left unchanged; empty folder received " + SampleData.EVENT_COUNT + " sample events";
            } finally {
                deleteTree(dir);
            }
        });
        t.test("PS-09", "Persistence", "TC-12", "Facade: every successful change is saved; failed requests are not",
                "A new system loaded from disk shows the change; rejected requests leave the files untouched", () -> {
            Path dir = tempDir();
            try {
                EventHubSystem a = system(dir, true);
                a.addEvent("E1", "Auto", "", T0, 2);
                a.signIn("S1", "One");
                Check.equal(Code.CONFIRMED, a.requestReservation("S1", "E1").code(), "reserve");
                long sizeBefore = Files.size(dir.resolve(FileStorage.RESERVATIONS));
                Check.equal(Code.DUPLICATE_RESERVATION, a.requestReservation("S1", "E1").code(), "duplicate");
                Check.equal(sizeBefore, Files.size(dir.resolve(FileStorage.RESERVATIONS)), "file unchanged by failure");
                EventHubSystem b = system(dir, false);
                b.load();
                Check.isTrue(b.reservations().hasActiveReservation("S1", "E1"), "reservation restored");
                return "reservation was on disk right after the call; the rejected duplicate left reservations.csv unchanged";
            } finally {
                deleteTree(dir);
            }
        });
    }
}
