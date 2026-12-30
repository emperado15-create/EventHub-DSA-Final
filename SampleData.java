package eventhub.service;

import eventhub.model.EventStatus;
import java.time.LocalDateTime;

/**
 * Small hand-made demonstration dataset (fictional events and students, no real personal data).
 * 8 events (two start at the same time, one has only 2 places, one is closed) and 10 students.
 */
public final class SampleData {
    private SampleData() { }

    public static final int EVENT_COUNT = 8;
    public static final int STUDENT_COUNT = 10;

    private static final String[][] EVENTS = {
        {"EV-001", "Intro to Data Structures Workshop", "Hands-on session on arrays, lists and stacks.", "2026-12-14T09:00", "30"},
        {"EV-002", "Career Talk: Software Engineering", "Guest speakers from local IT companies.", "2026-12-14T09:00", "2"},
        {"EV-003", "Research Writing Seminar", "Writing and citing a technical paper.", "2026-12-15T13:30", "50"},
        {"EV-004", "Java Programming Bootcamp", "From classes to a small GUI application.", "2026-12-16T08:00", "25"},
        {"EV-005", "Cybersecurity Awareness Forum", "Staying safe online on and off campus.", "2026-12-17T14:00", "40"},
        {"EV-006", "Student Leadership Summit", "Planning and running student activities.", "2026-12-18T10:00", "100"},
        {"EV-007", "Data Science Basics Talk", "What data scientists do and how to start.", "2026-12-19T15:00", "20"},
        {"EV-008", "Mobile App Design Workshop", "Registration closed.", "2026-12-12T10:00", "15"},
    };

    private static final String[] NAMES = {
        "Ana Reyes", "Ben Santos", "Carla Dizon", "Diego Lim", "Ella Cruz",
        "Felix Tan", "Gina Ramos", "Hugo Bautista", "Iris Navarro", "Jon Aquino"
    };

    /**
     * Writes the sample dataset into a data folder (default "data"): java -cp out eventhub.service.SampleData [folder] [--force]
     * Refuses to run when the folder already holds saved data, unless --force is given.
     */
    public static void main(String[] args) {
        boolean force = false;
        String folder = "data";
        for (String arg : args) {
            if (arg.equals("--force")) {
                force = true;
            } else {
                folder = arg;
            }
        }
        java.nio.file.Path dir = java.nio.file.Path.of(folder);
        if (new eventhub.storage.FileStorage(dir).hasSavedData() && !force) {
            System.out.println("The folder \"" + dir + "\" already contains saved data. Nothing was written."
                    + " Use a different folder, or add --force to replace it.");
            return;
        }
        EventHubSystem system = new EventHubSystem(dir);
        populate(system);
        addDemoReservations(system);
        System.out.println("Sample data written to " + dir.toAbsolutePath() + ": " + system.catalog().eventCount()
                + " events, " + system.reservations().stats().studentCount() + " students.");
    }

    /** Adds the sample events and students. Works on an empty system. */
    public static void populate(EventHubSystem system) {
        for (String[] e : EVENTS) {
            system.addEvent(e[0], e[1], e[2], LocalDateTime.parse(e[3]), Integer.parseInt(e[4]));
        }
        system.setEventStatus("EV-008", EventStatus.CLOSED);
        for (int i = 0; i < NAMES.length; i++) {
            system.signIn(String.format("2026-%04d", i + 1), NAMES[i]);
        }
    }

    /** Adds a few reservations so the waiting list can be demonstrated: EV-002 is full with one student waiting. */
    public static void addDemoReservations(EventHubSystem system) {
        system.requestReservation("2026-0001", "EV-001");
        system.requestReservation("2026-0002", "EV-001");
        system.requestReservation("2026-0001", "EV-002");
        system.requestReservation("2026-0002", "EV-002");
        system.requestReservation("2026-0003", "EV-002");   // event full -> waiting list
    }
}
