# EventHub — Known Limitations and Disclosures

This list is meant to be **disclosed in the manuscript, the presentation and to the instructor**. Nothing here has been hidden or softened.

## A. Security and access (must be disclosed)

1. **Organizer access is a role choice, not authentication.** Anyone who presses "Continue as organizer" gets every organizer function. There is no password, so the manuscript requirement that organizer functions are "available only to the organizer role" is met in the sense of *separate screens*, not *access control*. A password was deliberately not added because a hard-coded password would be exposed in the public repository.
2. **Student sign-in is identification, not authentication.** Anyone who knows a student ID and the exact registered name can act as that student. The only protection is that an ID cannot be registered under two different names.
3. Data files are plain text (CSV), unencrypted, containing student IDs and names. No other personal data is stored.

## B. Design limitations

4. **The date index (binary search tree) is not self-balancing.** Adding events in chronological order produces a tree as tall as the number of events; inserts and searches then become O(n). Measured in benchmark B3 (n = 10,000: ≈ 72 µs per insert for ascending order vs. ≈ 0.28 µs for random order). Chronological browsing through the tree still returns correct results; only speed suffers. Loading a data folder whose events were saved in date order rebuilds the skewed tree. An AVL or red-black tree would fix this.
4b. The consistency check (`checkConsistency`) and several queries are O(n) or O(n·m); fine for campus-size data, not tuned for very large data.
5. **The prefix tree matches title *words*, not substrings** ("ware" will not find "Software"). The *Title contains* mode (linear search) covers substrings. Removing an event from a word shared by k events costs O(k).
6. **Every successful change rewrites all five data files** (benchmark B10: roughly 23 ms to save and 240 ms to load 5,000 events with 10,000 reservations on the test machine). Fine at small sizes; it grows with the amount of data.
7. **Single user, single instance.** There is no file locking or concurrency control. Two copies of the application using the same data folder will overwrite each other's saves.
8. **No date logic:** the system does not stop reservations for events whose date has passed, does not close events automatically, and uses the computer's local clock for timestamps (no time zones).
9. **Event removal is restricted** to events with no active reservations and nobody waiting; cancelled records of a removed event stay and display "(removed event)". Event IDs and capacities cannot be changed in the edit form (capacity has its own action).
10. **Waiting-list entries that were cancelled stay in the queue until they reach the front** (a queue cannot remove from the middle). They are skipped and never promoted.
11. No notifications (email/SMS), no payments, no reports/export, no search history, no paging of very large result tables.
12. Titles, descriptions and names are limited to 100, 500 and 60 characters; IDs to letters, digits, `.`, `_`, `-` (30 characters).

## C. Testing limitations

13. **The real application window was never opened during development.** The development environment had a headless Java runtime. The screens are tested as Swing components (buttons pressed, tables read), but the two thin window wrappers (`MainFrame`, `EventFormDialog`), the real `JOptionPane` pop-ups, look and feel, layout on different screen sizes, and keyboard/mouse focus have **not** been verified. Run `run.bat` once and click through the application before submitting.
14. **Windows scripts were not run on Windows.** `build.bat`, `run.bat`, `run-tests.bat` and `run-benchmarks.bat` were written carefully but could only be reviewed, not executed, in the Linux environment. The equivalent Linux scripts and the underlying `javac`/`java` commands were executed. If a script fails, use the manual commands in `README.md`.
15. **Tested on one platform:** OpenJDK 21 on Linux (one CPU core). The code compiles at language level 17, but it was not compiled or run on a real Java 17 JDK or on Windows/macOS.
16. **No unit-test framework** (JUnit) is used; a small custom runner is. Mutation testing was performed by hand during development and the scripts are not in the repository (`TEST_REPORT.md` section 3).
17. **No usability testing** with real users and no accessibility testing (screen readers, keyboard-only use, high-contrast).
18. **Screenshots** in `docs/screenshots/` are rendered off-screen from the real screens (Nimbus look and feel) in the Linux environment; retake them from the running application for the manuscript.

## D. Benchmark limitations

19. Measured in **one single-core virtual machine**, Java 21. Absolute times will differ on the group's computer; trends and ratios are the meaningful results. Re-run with `run-benchmarks.bat` and report that machine's specification.
20. Small workloads (a trial under about 1 ms) varied by up to 2–3× between repeated runs. The report discloses the variation it observed (B6 order check, B7B two runs) and draws conclusions only from large differences.
21. Memory use and the GUI were not measured. Explanations of *why* some numbers look as they do (for example cache effects) are marked as hypotheses and were not tested.
22. Five result files were re-quoted by a script after a CSV-writing bug (values unchanged); one benchmark run's CSV was overwritten by a runner bug (its console output is kept). Both are described in `BENCHMARK_REPORT.md` section 5.

## E. Project-level disclosures

23. **Instructor approval** of the Final Term algorithm set (merge sort, binary search, prefix tree) is **not recorded**. Do not claim approval without the instructor's reply.
24. **The earlier Midterm manuscript describes a Prelim/Midterm application that did not exist.** The Final manuscript must describe the real history: the system was built during the Final Term. Appendices for correction logs and contribution records must be filled in truthfully by the group.
25. The official IMRaD template and the manuscript template were not available while building the code, so no formatting claims are made here.
26. A **performance defect** was found by benchmarking (prefix-tree build was quadratic for common words) and fixed during development; this is documented rather than hidden (`BENCHMARK_REPORT.md` 3.9.1).
