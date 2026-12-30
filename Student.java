package eventhub.model;

import eventhub.util.Validators;

/** A student who reserves events. Only the identifier and the name are stored (no sensitive data). */
public record Student(String studentId, String name) {
    public Student {
        studentId = Validators.requireId("Student ID", studentId);
        name = Validators.requireText("Student name", name, 60);
    }
}
