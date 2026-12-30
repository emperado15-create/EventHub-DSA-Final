package eventhub.service;

import eventhub.model.EventStatus;
import eventhub.storage.FileStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.function.Supplier;

/**
 * Entry point used by the GUI. It owns the two services and the storage component and saves the
 * data files after every successful change. The services themselves know nothing about files,
 * so tests and benchmarks can use them directly without any disk input or output.
 */
public class EventHubSystem {
    private final FileStorage storage;
    private final Supplier<LocalDateTime> clock;
    private final boolean autoSave;
    private EventCatalogService catalog;
    private ReservationService reservations;

    public EventHubSystem(Path dataDir) {
        this(dataDir, LocalDateTime::now, true);
    }

    public EventHubSystem(Path dataDir, Supplier<LocalDateTime> clock, boolean autoSave) {
        this.storage = new FileStorage(dataDir);
        this.clock = clock;
        this.autoSave = autoSave;
        resetEmpty();
    }

    private void resetEmpty() {
        catalog = new EventCatalogService();
        reservations = new ReservationService(catalog, clock);
    }

    /**
     * Loads saved data. If nothing is saved, or the saved data is unreadable, the system starts
     * empty and the returned text explains what happened (shown as a warning at startup).
     */
    public FileStorage.LoadReport load() {
        resetEmpty();
        FileStorage.LoadReport report = storage.load(catalog, reservations);
        if (!report.loaded()) {
            resetEmpty();   // discard anything partially loaded
            if (storage.hasSavedData()) {
                // The files exist but cannot be read. Keep a copy, because the next successful change
                // would otherwise overwrite them with the (empty) current state.
                try {
                    Path backup = storage.backupExistingFiles();
                    report = new FileStorage.LoadReport(false, report.message()
                            + " The unreadable files were copied to \"" + backup + "\".");
                } catch (IOException ex) {
                    report = new FileStorage.LoadReport(false, report.message()
                            + " WARNING: a backup copy could not be made (" + ex.getMessage() + ").");
                }
            }
        }
        return report;
    }

    public Result save() {
        try {
            storage.save(catalog, reservations);
            return Result.ok(Result.Code.OK, "Data saved.");
        } catch (IOException ex) {
            return Result.fail(Result.Code.INVALID_INPUT, "Could not save data: " + ex.getMessage());
        }
    }

    public EventCatalogService catalog() { return catalog; }
    public ReservationService reservations() { return reservations; }
    public FileStorage storage() { return storage; }

    // ---- operations used by the GUI: run the service, then save if data changed ----

    public Result addEvent(String id, String title, String description, LocalDateTime start, int capacity) {
        return saved(catalog.addEvent(id, title, description, start, capacity));
    }

    public Result updateEventDetails(String id, String title, String description, LocalDateTime start) {
        return saved(catalog.updateEventDetails(id, title, description, start));
    }

    public Result removeEvent(String id) {
        return saved(catalog.removeEvent(id));
    }

    public Result setEventStatus(String id, EventStatus status) {
        return saved(reservations.setEventStatus(id, status));
    }

    public Result updateCapacity(String id, int capacity) {
        return saved(reservations.updateCapacity(id, capacity));
    }

    public Result signIn(String studentId, String name) {
        return saved(reservations.signIn(studentId, name));
    }

    public Result requestReservation(String studentId, String eventId) {
        return saved(reservations.requestReservation(studentId, eventId));
    }

    public Result cancelReservation(String reservationId) {
        return saved(reservations.cancelReservation(reservationId));
    }

    public Result leaveWaitingList(String studentId, String eventId) {
        return saved(reservations.leaveWaitingList(studentId, eventId));
    }

    private Result saved(Result result) {
        if (autoSave && result.changedData()) {
            Result s = save();
            if (!s.isSuccess()) {
                return result.withNote("(Warning: " + s.message() + ")");
            }
        }
        return result;
    }
}
