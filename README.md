# EventHub — Campus Event Reservation System

A Java Swing desktop application for reserving seats at campus events, built to demonstrate **custom data structures and algorithms** in a working system.
Course project for **Data Structures and Algorithms**, University of Negros Occidental – Recoletos (UNO-R), College of Information Technology.

**Group:** Emperado, Jhonie P. · Palces, Jhemrex · Suarez, Neljhun

> Status: complete and tested as described in `TEST_REPORT.md`. Read `KNOWN_LIMITATIONS.md` before relying on it: notably, **organizer access is a role choice without a password**, and the Windows scripts and the real application window have not been run on Windows by the author of the code (see section 8).

## 1. What it does

* **Students:** sign in with ID and name (first sign-in registers), browse and search events, reserve a place, join a first-in-first-out waiting list when an event is full, leave the waiting list, cancel a reservation (the next waiting student is promoted automatically), see their reservations, waiting places and recent actions.
* **Organizer:** add, edit, close/reopen and remove events, change capacity (raising it promotes waiting students; lowering it below the reservations keeps them and warns), see every reservation and waiting list, the recent-action history, and a live **data-structure monitor** with a consistency check.
* **Searching and sorting:** five search modes, each naming the technique used and the time it took; sorting by title, date, capacity or available places.
* **Saving:** automatic after every change, in plain CSV files. Unreadable data is backed up before anything can overwrite it.

## 2. Data structures and algorithms (all written by the group)

| Technique | Where it is used |
|---|---|
| Resizable array (`DynamicArray`) | Event catalog |
| Singly linked list (`SinglyLinkedList`) | Reservation records |
| Stack (`ArrayStack`) | Recent reservation actions |
| Queue (`LinkedQueue`) | Waiting list of each event |
| Hash table with chaining (`ChainedHashTable`) | Event ID lookup, duplicate-reservation check, student registry |
| Binary search tree, recursive (`EventBST`) | Chronological browsing |
| **Merge sort** | Sorting event lists |
| **Binary search** | Exact-title search on a sorted index |
| **Prefix tree (trie)** | Title-word autocomplete |

Details: `TECHNICAL_DOCUMENTATION.md` and `docs/ALGORITHMS.md`. Measured performance: `BENCHMARK_REPORT.md`.

## 3. Requirements

* **JDK 17 or newer** (a JDK, not only a JRE: you need `javac`). Developed and tested on OpenJDK 21. Free options: Eclipse Temurin or Microsoft Build of OpenJDK.
* No other software or libraries. No internet connection needed.
* Python 3 + matplotlib are **optional**, only to regenerate charts (`tools/build_reports.py`).

Check your installation in a Command Prompt:
```
javac -version
java -version
```
Both must print a version of 17 or higher.

## 4. Run it on Windows

1. Extract the ZIP to a folder (spaces in the folder name are fine).
2. Double-click **`run.bat`** (or run it in Command Prompt).
   * The first time it compiles the program into the `out` folder, then copies the demo data from `sample-data` to a new `data` folder, then opens the application.
   * Your changes are saved in `data`. Delete the `data` folder to go back to the demo data. `sample-data` is never modified.
3. On the start screen choose **student** (try ID `2026-0001`, name `Ana Reyes`) or **organizer**.

**If `run.bat` does not work**, run the commands yourself from the project folder:
```
mkdir out
javac -encoding UTF-8 -d out -sourcepath src src\eventhub\gui\EventHubApp.java
xcopy /e /i sample-data data
java -cp out eventhub.gui.EventHubApp data
```
Common problems: *'javac' is not recognized* → install a JDK and add its `bin` folder to PATH (or reopen the Command Prompt after installing). *Build FAILED* → check `javac -version` is 17+.

**Linux / macOS:** `./run.sh` (same behaviour).

## 5. Run the tests

```
run-tests.bat          (Windows)        ./run-tests.sh   (Linux/macOS)
```
This builds the project and runs both test programs (112 unit/service/algorithm/persistence tests and 12 GUI tests). Results are written to `test-results/`. Both programs exit with code 0 only if every test passes. See `TEST_REPORT.md` for the results and what is *not* covered.

## 6. Run the benchmarks

```
run-benchmarks.bat     (about 10–15 minutes; close other programs first)
```
Writes CSV files to `benchmark-results/`. Results depend on your computer; the shipped results were measured in a single-core Linux VM (`benchmark-results/environment.txt`). Selected benchmarks: `java -cp out eventhub.benchmark.BenchmarkRunner B1 B9`.

## 7. Using the application

* **Search box:** pick a mode, type, press Search (the *prefix tree* mode updates while you type). The line under the controls tells you which technique ran and how long it took.
* **Student:** select an event → *Reserve / join waiting list*. *My reservations* tab → cancel a reservation or leave a waiting list. A pop-up reports every outcome.
* **Organizer:** *Manage events* tab for the event buttons; *Reservations & waiting lists* to inspect one event; *Data-structure monitor* → *Run consistency check*.
* Demo data: 8 events (two start at the same time, `EV-002` has only 2 places and is full with one student waiting, `EV-008` is closed) and 10 students `2026-0001`…`2026-0010`.

## 8. Important notes before submission

* The development environment could not open real windows, so **please run `run.bat` once and click through every screen** before recording videos or submitting. See `KNOWN_LIMITATIONS.md` items 13–15.
* Screenshots in `docs/screenshots/` were rendered off-screen from the real screens; retake them from the running application for your manuscript.
* If saved data in `data/` ever cannot be read, the application starts empty, warns you, and keeps a copy of the unreadable files in `data/backup-…`.
* Never commit your `data` folder (it is git-ignored) — it holds student IDs and names.

## 9. Project structure

```
EventHub/
├── src/eventhub/
│   ├── model/      events, reservations, students, enums
│   ├── ds/         the six custom data structures
│   ├── algo/       merge sort, binary search, prefix tree, insertion-sort baseline
│   ├── util/       input validation
│   ├── service/    business rules, search/sort entry point, facade, sample data
│   ├── storage/    CSV persistence
│   ├── gui/        Swing screens
│   ├── test/       test programs, screenshot renderer
│   └── benchmark/  benchmark runner
├── sample-data/        demo data (copied to data/ on first run)
├── docs/               ALGORITHMS.md, DECISIONS.md, screenshots/
├── test-results/       results of the last test run (CSV)
├── benchmark-results/  raw benchmark data, charts, environment
├── tools/build_reports.py   optional: rebuilds charts and reports
├── build.bat run.bat run-tests.bat run-benchmarks.bat   (and .sh versions)
├── README.md  TECHNICAL_DOCUMENTATION.md  TEST_REPORT.md
├── BENCHMARK_REPORT.md  KNOWN_LIMITATIONS.md  GITHUB_DESCRIPTION.md
└── .gitignore
```

## 10. Screenshots

| | |
|---|---|
| ![Start](docs/screenshots/01-start.png) | ![Browse](docs/screenshots/02-student-browse-events.png) |
| ![Prefix search](docs/screenshots/03-student-prefix-search.png) | ![My reservations](docs/screenshots/04-student-my-reservations.png) |
| ![Organizer](docs/screenshots/05-organizer-manage-events.png) | ![Waiting list](docs/screenshots/06-organizer-reservations-waiting-list.png) |
| ![Activity](docs/screenshots/07-organizer-recent-activity.png) | ![Monitor](docs/screenshots/08-organizer-data-structure-monitor.png) |

## 11. Academic integrity

This repository contains no passwords, keys or personal data. Test results and benchmark results are the actual output of the included programs. Limitations and open issues are listed openly in `KNOWN_LIMITATIONS.md`.
