package eventhub.gui;

/** Who is using the application: a signed-in student, or the organizer. */
public record Session(Role role, String studentId, String studentName) {

    public enum Role { STUDENT, ORGANIZER }

    public static Session student(String studentId, String name) {
        return new Session(Role.STUDENT, studentId, name);
    }

    public static Session organizer() {
        return new Session(Role.ORGANIZER, null, "Organizer");
    }

    public boolean isStudent() { return role == Role.STUDENT; }
    public boolean isOrganizer() { return role == Role.ORGANIZER; }
}
