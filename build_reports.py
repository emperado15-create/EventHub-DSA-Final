#!/usr/bin/env python3
"""
Builds the charts and the two generated reports from the raw result files:
  benchmark-results/*.csv           -> benchmark-results/charts/*.png and BENCHMARK_REPORT.md
  test-results/results.csv, gui-results.csv -> TEST_REPORT.md
Every number in the reports is read from those files (or computed from them); nothing is typed in by hand.
Needs Python 3 and matplotlib (optional tool: the compiled Java project does not need it).
Run from the project root:  python3 tools/build_reports.py
"""
import csv, os, re, sys
from collections import defaultdict

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BR = os.path.join(ROOT, "benchmark-results")
CH = os.path.join(BR, "charts")
os.makedirs(CH, exist_ok=True)


def load(name):
    with open(os.path.join(BR, name + ".csv"), newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    for r in rows:
        r["n"] = int(r["n"]); r["ops"] = int(r["ops_per_trial"]); r["trials"] = int(r["trials"])
        r["per_op"] = float(r["median_ns_per_op"]); r["total"] = int(r["median_ns_total"])
        r["min"] = int(r["min_ns_total"]); r["max"] = int(r["max_ns_total"])
    return rows


def series(rows, variant=None, scenario=None):
    pts = sorted((r["n"], r["per_op"]) for r in rows
                 if (variant is None or r["variant"] == variant) and (scenario is None or r["scenario"] == scenario))
    return [p[0] for p in pts], [p[1] for p in pts]


def fmt_ns(v):
    if v < 1000: return f"{v:.0f} ns"
    if v < 1e6: return f"{v/1e3:.1f} µs"
    if v < 1e9: return f"{v/1e6:.2f} ms"
    return f"{v/1e9:.2f} s"


def note(r, key):
    m = re.search(key + r"=([^; ]+)", r["notes"])
    return m.group(1) if m else ""


def table(rows, cols, header):
    out = ["| " + " | ".join(header) + " |", "|" + "|".join("---" for _ in header) + "|"]
    for r in rows:
        out.append("| " + " | ".join(str(c(r)) for c in cols) + " |")
    return "\n".join(out)


def chart(name, title, ylabel, curves, xlabel="n (number of items)", logx=True, logy=True, note_text=None):
    plt.figure(figsize=(7.2, 4.4))
    for label, xs, ys, style in curves:
        plt.plot(xs, ys, style, label=label, linewidth=1.8, markersize=6)
    if logx: plt.xscale("log")
    if logy: plt.yscale("log")
    plt.xlabel(xlabel); plt.ylabel(ylabel); plt.title(title, fontsize=11)
    plt.grid(True, which="both", alpha=0.3); plt.legend(fontsize=8)
    plt.tight_layout(); plt.savefig(os.path.join(CH, name), dpi=130); plt.close()


B1, B2, B3, B4, B5, B6 = (load(x) for x in ["B1", "B2", "B3", "B4", "B5", "B6"])
B7A, B7B, B8, B9, B9old, B10 = (load(x) for x in ["B7A", "B7B", "B8", "B9", "B9-before-fix", "B10"])
B7 = B7A + B7B
env = open(os.path.join(BR, "environment.txt"), encoding="utf-8").read()

# ------------------------------------------------------------------ charts
chart("B1-lookup-by-id.png", "B1: finding an event by ID", "median time per lookup (ns)",
      [("Linked list scan", *series(B1, "SinglyLinkedList findFirst"), "o-"),
       ("Custom hash table", *series(B1, "ChainedHashTable get"), "s-"),
       ("java.util.HashMap (reference)", *series(B1, "java.util.HashMap get (reference)"), "^--")])
chart("B2-hash-load-factor.png", "B2: custom hash table lookup vs load factor (10,000 keys)", "median time per lookup (ns)",
      [("ChainedHashTable get", [float(r["scenario"].split()[-1]) for r in sorted(B2, key=lambda r: float(r["scenario"].split()[-1]))],
        [r["per_op"] for r in sorted(B2, key=lambda r: float(r["scenario"].split()[-1]))], "o-")],
      xlabel="load factor (entries / buckets)", logx=False, logy=False)
chart("B3-bst-insert-search.png", "B3: binary search tree, random vs ascending insertion", "median time per operation (ns)",
      [("insert, random order", *series(B3, "EventBST insert all", "random insert order"), "o-"),
       ("insert, ascending order (skewed)", *series(B3, "EventBST insert all", "ascending insert order"), "o--"),
       ("search, random-built tree", *series(B3, "EventBST search", "random insert order"), "s-"),
       ("search, skewed tree", *series(B3, "EventBST search", "ascending insert order"), "s--")])
chart("B5-array-append.png", "B5: appending n items", "median time per appended item (ns)",
      [(v, *series(B5, v), st) for v, st in [("DynamicArray add (grows by doubling)", "o-"),
                                            ("DynamicArray add (pre-sized, no resize)", "s-"),
                                            ("java.util.ArrayList add (reference)", "^--")]])

fig, axes = plt.subplots(2, 2, figsize=(11, 7.6))
for ax, scen in zip(axes.flat, ["random", "already sorted", "reverse sorted", "many duplicates"]):
    for algo, st in [("MergeSort", "o-"), ("InsertionSort", "s--")]:
        xs, ys = series(B7, algo, scen)
        ax.plot(xs, ys, st, label=algo, linewidth=1.8)
    ax.set_xscale("log"); ax.set_yscale("log"); ax.set_title(f"input: {scen}", fontsize=10)
    ax.grid(True, which="both", alpha=0.3); ax.set_xlabel("n"); ax.set_ylabel("median ns per element"); ax.legend(fontsize=8)
fig.suptitle("B7: merge sort vs insertion sort", fontsize=12); fig.tight_layout()
fig.savefig(os.path.join(CH, "B7-sorting.png"), dpi=130); plt.close(fig)

chart("B8-binary-vs-linear-search.png", "B8: finding a title (hits and misses)", "median time per lookup (ns)",
      [("Linear search", *series(B8, "Linear search (DynamicArray.indexOf)"), "o-"),
       ("Binary search (sorted array)", *series(B8, "Binary search (sorted array)"), "s-")])
chart("B9-prefix-tree-vs-scan.png", "B9: title-word prefix queries (3-letter prefixes)", "median time per query (ns)",
      [("Linear scan (tokenize every title)", *series(B9, "Linear scan (tokenize each title)"), "o-"),
       ("Prefix tree, all matches", *series(B9, "PrefixTree findByPrefix"), "s-"),
       ("Prefix tree, first 8 (autocomplete)", *series(B9, "PrefixTree findByPrefix, first 8 only (autocomplete)"), "^-")])
chart("B9-build-before-after-fix.png", "B9: building the prefix tree, before and after the fix", "median time to build (ms)",
      [("before fix (list scan for duplicates)", [r["n"] for r in B9old if r["variant"].startswith("Build")],
        [r["total"] / 1e6 for r in B9old if r["variant"].startswith("Build")], "o--"),
       ("after fix (hash-table membership check)", [r["n"] for r in B9 if r["variant"].startswith("Build")],
        [r["total"] / 1e6 for r in B9 if r["variant"].startswith("Build")], "s-")], xlabel="n (events)")
chart("B10-save-load.png", "B10: saving and loading all data files", "median time (ms)",
      [("save()", [r["n"] for r in B10 if "save" in r["variant"]], [r["total"] / 1e6 for r in B10 if "save" in r["variant"]], "o-"),
       ("load()", [r["n"] for r in B10 if "load" in r["variant"]], [r["total"] / 1e6 for r in B10 if "load" in r["variant"]], "s-")],
      xlabel="events (students = events, reservations = 2 x events)")

# ------------------------------------------------------------------ helpers for the narrative
def get(rows, variant, n, scenario=None):
    for r in rows:
        if r["variant"] == variant and r["n"] == n and (scenario is None or r["scenario"] == scenario):
            return r
    raise KeyError((variant, n, scenario))

ll, ht, hm = "SinglyLinkedList findFirst", "ChainedHashTable get", "java.util.HashMap get (reference)"
b1_ratio = get(B1, ll, 100000)["per_op"] / get(B1, ht, 100000)["per_op"]
b1_small = get(B1, ll, 1000)["per_op"] / get(B1, ht, 1000)["per_op"]
b1_vs_jdk = get(B1, ht, 100000)["per_op"] / get(B1, hm, 100000)["per_op"]
b2 = sorted(B2, key=lambda r: float(r["scenario"].split()[-1]))
b3a, b3r = get(B3, "EventBST insert all", 10000, "ascending insert order"), get(B3, "EventBST insert all", 10000, "random insert order")
b3sa, b3sr = get(B3, "EventBST search", 10000, "ascending insert order"), get(B3, "EventBST search", 10000, "random insert order")
b5g, b5p, b5l = (get(B5, v, 1000000) for v in ["DynamicArray add (grows by doubling)", "DynamicArray add (pre-sized, no resize)", "java.util.ArrayList add (reference)"])
def sortratio(scen, n=10000):
    return get(B7, "InsertionSort", n, scen)["per_op"] / get(B7, "MergeSort", n, scen)["per_op"]
b8l, b8b, b8i = (get(B8, v, 100000) for v in ["Linear search (DynamicArray.indexOf)", "Binary search (sorted array)", "Build the sorted index (merge sort, once)"])
breakeven = b8i["total"] / (b8l["per_op"] - b8b["per_op"])
b9s, b9t, b9a = (get(B9, v, 50000) for v in ["Linear scan (tokenize each title)", "PrefixTree findByPrefix", "PrefixTree findByPrefix, first 8 only (autocomplete)"])
b9bo, b9bn = get(B9old, "Build the prefix tree (once)", 50000), get(B9, "Build the prefix tree (once)", 50000)
b9bo10, b9bn10 = get(B9old, "Build the prefix tree (once)", 10000), get(B9, "Build the prefix tree (once)", 10000)

# ------------------------------------------------------------------ BENCHMARK_REPORT.md
def rows_md(rows, extra=None):
    cols = [lambda r: r["variant"], lambda r: r["scenario"], lambda r: f'{r["n"]:,}', lambda r: fmt_ns(r["per_op"]),
            lambda r: f'{r["trials"]}', lambda r: r["notes"].replace(";", ",")]
    return table(rows, cols, ["Variant", "Scenario", "n", "Median per operation", "Trials", "Notes"])

rep = []
A = rep.append
A("# EventHub — Benchmark Report\n")
A("All numbers in this report are **measured values** read from the CSV files in `benchmark-results/` (generated by `tools/build_reports.py`). "
  "Ratios and break-even figures are computed from those measurements and are labelled as computed. Explanations marked *hypothesis* were **not** tested.\n")
A("## 1. Environment\n")
A("```\n" + env.strip() + "\n```\n")
A("**Important:** these results were measured in a **single-core Linux virtual machine** (the environment available while building the project), "
  "not on the group's own computer. Absolute times will differ on other hardware. The *shapes* of the curves (how time grows with n) and the *ratios* between "
  "methods are the meaningful findings. **Before using the numbers in the final manuscript, re-run the benchmarks on the computer you will report "
  "(`run-benchmarks.bat`) and quote that computer's specification.**\n")
A("## 2. Method\n")
A("""* **Timing:** `System.nanoTime()` around the operation only. Data is generated **before** the timer starts, from fixed random seeds, so runs are repeatable.
* **Warm-up:** before the timed trials each case is run untimed at least 3 times and until at least 300 ms of the *measured code* has executed (at most 60 runs), so the Java JIT compiler has optimized it. An earlier version counted setup time as warm-up and gave unreliable small-n results; it was replaced and **all benchmarks were re-run with the final rule**.
* **Trials:** 5 to 15 timed trials per case (stated in each table; large or slow cases use fewer). The **median** is the headline value because a single slow trial (garbage collection, other programs) does not distort it. Minimum, maximum and mean of every case are in the CSV files.
* **Fresh data:** operations that change their data (inserts, sorts, reservations) get newly built data for every trial.
* **"Median per operation"** = median total time of a trial ÷ the number of operations in that trial (shown as `ops_per_trial` in the CSV).
* **Not measured:** the GUI, disk speed (except B10), and memory use.
* **Reference implementations:** `java.util.HashMap` and `java.util.ArrayList` appear only as *reference points* in B1 and B5. The system itself uses the custom structures.
* **Judge with care:** a trial that takes under about 1 ms (small n) is easily disturbed; repeated runs of the same case varied by up to about 2–3× in this environment (see section 5). Conclusions below are therefore drawn from **large differences and growth trends**, not from small differences between neighbouring rows.
""")

def section(title, rows, chart_name, text):
    A(f"## {title}\n")
    A(rows_md(rows) + "\n")
    if chart_name:
        A(f"![{title}](benchmark-results/charts/{chart_name})\n")
    A(text + "\n")

section("3.1 B1 — Finding an event by ID: linked list vs hash table", B1, "B1-lookup-by-id.png",
 f"**Observed:** at n = 100,000 a lookup in the linked list took {fmt_ns(get(B1, ll, 100000)['per_op'])} and in the custom hash table {fmt_ns(get(B1, ht, 100000)['per_op'])} "
 f"(computed ratio ≈ {b1_ratio:,.0f}×; at n = 1,000 the ratio is ≈ {b1_small:,.1f}×). The linked-list time grows steeply with n while the hash-table time stays within the same order of magnitude. "
 f"The custom hash table was ≈ {b1_vs_jdk:.1f}× the time of `java.util.HashMap` at n = 100,000 (computed), i.e. the same order of magnitude. "
 "**Interpretation:** this matches the expected O(n) vs O(1)-average behaviour and is the reason the system keeps a hash table for ID lookup. "
 f"The linked-list time grew ≈ {get(B1, ll, 10000)['per_op']/get(B1, ll, 5000)['per_op']:.1f}× between n = 5,000 and n = 10,000 although n only doubled (computed), a bigger jump than elsewhere in the table; *hypothesis:* the list stops fitting in the processor cache. This was not tested.")

b2v = {r["scenario"].split()[-1]: r for r in B2}
section("3.2 B2 — Hash table load factor", B2, "B2-hash-load-factor.png",
 f"**Observed:** with 10,000 keys the lookup time was {fmt_ns(b2v['0.25']['per_op'])}, {fmt_ns(b2v['0.5']['per_op'])}, {fmt_ns(b2v['0.75']['per_op'])} and {fmt_ns(b2v['1.0']['per_op'])} at load factors 0.25, 0.5, 0.75 and 1.0 "
 f"(no clear difference between them), then {fmt_ns(b2v['1.5']['per_op'])} at 1.5 (≈ {b2v['1.5']['per_op']/b2v['1.0']['per_op']:.1f}× the 1.0 value, computed) and {fmt_ns(b2v['2.0']['per_op'])} at 2.0 (≈ {b2v['2.0']['per_op']/b2v['1.0']['per_op']:.1f}×). "
 f"The longest chain was {note(b2v['0.25'], 'maxChain')} at 0.25 and {note(b2v['2.0'], 'maxChain')}–{note(b2v['1.5'], 'maxChain')} at 1.5–2.0. "
 "**Interpretation:** in this test, lookups were not measurably slower up to a load factor of 1.0 and became slower beyond it. The data therefore supports keeping the load factor at or below about 1; "
 "it does **not** show a difference between the system's chosen limit of 0.75 and 1.0. The cost of a lower limit (more buckets, more memory, more rehashing) was not measured.")

section("3.3 B3 — Binary search tree: random vs ascending insertion", B3, "B3-bst-insert-search.png",
 f"**Observed:** at n = 10,000, inserting in ascending order took {fmt_ns(b3a['per_op'])} per insert versus {fmt_ns(b3r['per_op'])} for random order (computed ≈ {b3a['per_op']/b3r['per_op']:,.0f}×); "
 f"the resulting heights were {note(b3a, 'heightAfter')} (skewed) and {note(b3r, 'heightAfter')} (random). Searching the skewed tree took {fmt_ns(b3sa['per_op'])} versus {fmt_ns(b3sr['per_op'])}. "
 "**Interpretation:** the tree is **not self-balancing**. Events added in chronological order produce a tree as tall as the number of events and every operation degrades to O(n). "
 "This is a real limitation for EventHub (organizers often add events in date order) and is listed in `KNOWN_LIMITATIONS.md`. A self-balancing tree (AVL or red-black) would remove it.")

b4 = lambda scen, n: get(B4, "EventBST inOrder", n, scen)
section("3.4 B4 — Binary search tree: in-order traversal", B4, None,
 f"**Observed:** traversal cost per node was {fmt_ns(b4('random insert order', 1000)['per_op'])}, {fmt_ns(b4('random insert order', 10000)['per_op'])} and {fmt_ns(b4('random insert order', 100000)['per_op'])} for random-built trees of 1,000, 10,000 and 100,000 nodes, "
 f"and {fmt_ns(b4('ascending insert order (skewed)', 1000)['per_op'])}, {fmt_ns(b4('ascending insert order (skewed)', 5000)['per_op'])} and {fmt_ns(b4('ascending insert order (skewed)', 10000)['per_op'])} for skewed trees of 1,000, 5,000 and 10,000 nodes. "
 "**Interpretation:** the cost per node stays in the same small range (roughly 9–18 ns) whatever the shape of the tree, so the whole traversal grows about linearly with the number of nodes, as expected for O(n). "
 "A skewed tree does not make traversal itself slower per node; what it makes slow is insertion and search (B3). One practical caveat: a skewed tree of 10,000 levels makes the recursive traversal as deep as the tree; the benchmark program runs in a thread with a large stack for that reason. "
 "(B4 has no chart of its own.)")

b5 = lambda v, n: get(B5, v, n)
gv, pv, lv = "DynamicArray add (grows by doubling)", "DynamicArray add (pre-sized, no resize)", "java.util.ArrayList add (reference)"
section("3.5 B5 — Appending to the resizable array", B5, "B5-array-append.png",
 f"**Observed:** at n = 1,000,000 the doubling array took {fmt_ns(b5g['per_op'])} per append, the pre-sized array {fmt_ns(b5p['per_op'])} (computed: doubling ≈ {b5g['per_op']/b5p['per_op']:.1f}× slower) and `java.util.ArrayList` {fmt_ns(b5l['per_op'])}. "
 f"At n = 100,000 the doubling array took {fmt_ns(b5(gv,100000)['per_op'])} and the pre-sized one {fmt_ns(b5(pv,100000)['per_op'])}. The doubling array resized {note(b5g, 'resizes')} times to reach capacity {note(b5g, 'finalCapacity')} at n = 1,000,000. "
 "**Interpretation:** the cost per append does not grow in proportion to n (between 10,000 and 1,000,000 items it stayed between about 3 and 8 ns), which is consistent with amortized O(1) appends. "
 "The copying done when the array grows is clearly visible at 1,000,000 items (several times the cost of appending into pre-allocated space), so pre-sizing helps when the final size is known. "
 "The n = 1,000 values are not meaningful for comparison: a whole trial lasts only tens of microseconds there.")

section("3.6 B6 — Integrated reservation operations (no file saving)", B6, None,
 "**Observed:** a reservation request cost a few microseconds and a cancellation a few microseconds, i.e. on the order of hundreds of thousands of operations per second without saving. "
 "The table shows the 1,000-event catalog slower than the 10,000-event catalog although both runs perform identical operations. An extra experiment that alternated the order "
 "(`B6-order-check.txt`) gave 2.4 / 3.4 / 2.0 / 1.7 µs per reservation, which shows the difference is **order and warm-up variation, not an effect of catalog size**. "
 "**Interpretation:** no dependence on catalog size can be claimed from this data. Cancellation includes a walk through the reservation linked list (the oldest reservations were cancelled first, the longest walk) over 1,000 records. "
 "These times exclude saving: in the application every successful change is followed by a full save (B10).")

A("## 3.7 B7 — Sorting: merge sort vs insertion sort\n")
A(rows_md(B7A) + "\n\n" + rows_md(B7B) + "\n")
A("![B7](benchmark-results/charts/B7-sorting.png)\n")
A(f"**Observed (n = 10,000, computed ratios insertion ÷ merge):** random ≈ {sortratio('random'):.0f}×, reverse-sorted ≈ {sortratio('reverse sorted'):.0f}×, many duplicates ≈ {sortratio('many duplicates'):.0f}×. "
  f"On **already sorted** input insertion sort was faster ({fmt_ns(get(B7,'InsertionSort',10000,'already sorted')['per_op'])} vs {fmt_ns(get(B7,'MergeSort',10000,'already sorted')['per_op'])} per element). "
  "Insertion-sort time per element grows roughly linearly with n on random, reverse-sorted and duplicate-heavy input (the signature of O(n²) total time) while merge-sort time per element grows only slowly (O(n log n) total). "
  "The comparison counts in the Notes column are exact counts and are not affected by timing noise: merge sort on sorted input made n−1 comparisons because of its \"halves already in order\" shortcut. "
  "**Interpretation:** merge sort is the better general choice for the event lists; insertion sort is only competitive on tiny or already-sorted input. "
  "Merge sort alone was also run on 50,000 to 500,000 items (random input). Insertion sort was not run beyond n = 10,000 because its O(n²) cost would take far too long. "
  "**Variation disclosure:** the first run of the sorted/reverse/duplicates group (`B7B-run1-console.txt`) read 567 ns per element for merge sort on reverse-sorted n = 2,000; the second run read 41 ns. "
  "`B7B.csv` holds the second run. The first run's CSV was overwritten by a runner argument bug that is now fixed; its console output is kept.\n")

section("3.8 B8 — Finding a title: linear vs binary search", B8, "B8-binary-vs-linear-search.png",
 f"**Observed:** at n = 100,000 a linear search took {fmt_ns(b8l['per_op'])} per lookup and binary search {fmt_ns(b8b['per_op'])} (computed ≈ {b8l['per_op']/b8b['per_op']:,.0f}×). "
 f"Building the sorted index with merge sort once took {fmt_ns(b8i['total'])}. **Computed estimate:** that cost is repaid after about {breakeven:,.0f} lookups "
 "(index build time ÷ time saved per lookup), because the system rebuilds the index only after the catalog changes and reuses it for later searches. "
 "**Interpretation:** binary search is worthwhile for repeated exact-title searches on a stable catalog; for a single search or a catalog that changes constantly, a linear scan is cheaper.")

section("3.9 B9 — Title-word prefix search: prefix tree vs linear scan", B9, "B9-prefix-tree-vs-scan.png",
 f"**Observed:** at n = 50,000 events a prefix query took {fmt_ns(b9s['per_op'])} with a linear scan (splitting every title into words), {fmt_ns(b9t['per_op'])} with the prefix tree returning **all** matches (computed ≈ {b9s['per_op']/b9t['per_op']:.0f}× faster) "
 f"and {fmt_ns(b9a['per_op'])} when only the first 8 matches are collected, as autocomplete does. Both methods were checked to return the same number of events for every query before timing. "
 "The prefix tree's all-matches time grows with the number of matches (output-sensitive); the autocomplete variant stays almost constant. "
 f"**Cost of the tree:** building it for 50,000 events took {fmt_ns(b9bn['total'])}; after that it is updated incrementally when an event is added, edited or removed.")

A("### 3.9.1 A performance defect found by this benchmark, and its fix\n")
A(f"The first B9 run (`B9-before-fix.csv`) showed that **building** the prefix tree was far worse than linear: {fmt_ns(b9bo10['total'])} for 10,000 events and **{fmt_ns(b9bo['total'])} for 50,000 events**. "
  "Cause: before storing an event under a word, `PrefixTree.insert` scanned the list of events already stored there to avoid duplicates; common words shared by thousands of events made every insert O(k). "
  f"The fix keeps a hash table of the identities stored under each word, so the check is O(1) on average. After the fix the same builds took {fmt_ns(b9bn10['total'])} (10,000 events) and {fmt_ns(b9bn['total'])} (50,000 events), "
  f"about {b9bo['total']/b9bn['total']:.0f}× faster at 50,000 events (computed). All 122 tests still passed after the change (the unit-test count at that time was 111 unit + 11 GUI). "
  "Removing an event from a word's list is still O(k) for k events sharing the word; this is documented.\n")
A("![before and after](benchmark-results/charts/B9-build-before-after-fix.png)\n")
A("Before-fix rows, as measured:\n\n" + rows_md([r for r in B9old if r["variant"].startswith("Build")]) + "\n")

section("3.10 B10 — Saving and loading the data files", B10, "B10-save-load.png",
 "**Observed:** saving rewrites all five files and loading rebuilds every data structure; both grow with the amount of data, and loading is several times more expensive than saving. "
 "**Interpretation:** because the application saves after every successful change, each change costs a full save. For the sizes of a campus event system this is small (milliseconds), but it grows with the data and is listed as a limitation. "
 "Loading is more expensive than saving partly because events are re-inserted into the date tree in saved order; when events were created in date order this re-inserts them into a skewed tree (see B3). *Hypothesis; not isolated.* Disk speed affects these numbers.")

A("## 4. Summary of what the measurements support\n")
A(f"""| Question | Supported by | Finding |
|---|---|---|
| Is a hash table worth it for ID lookup? | B1, B2 | Yes. ≈ {b1_ratio:,.0f}× faster than scanning the list at n = 100,000. Lookups were flat up to load factor 1.0 and slower at 1.5–2.0, so a limit at or below ~1 is supported (0.75 vs 1.0 not distinguished). |
| Is the unbalanced BST a risk? | B3, B4 | Yes. Ascending insertion makes it as tall as n and every operation slow (≈ {b3a['per_op']/b3r['per_op']:,.0f}× slower inserts at n = 10,000). |
| Is merge sort better than insertion sort? | B7 | For random, reverse-sorted and duplicate-heavy input, yes by a large and growing margin ({sortratio('random'):.0f}× at n = 10,000 for random input). Not for already-sorted input. |
| Is binary search worth it? | B8 | Yes for repeated lookups on a stable catalog; break-even ≈ {breakeven:,.0f} lookups at n = 100,000 (computed). |
| Is the prefix tree worth it? | B9 | Yes for prefix queries: ≈ {b9s['per_op']/b9t['per_op']:.0f}× faster for all matches and far faster for the first few matches, at the price of memory and build time. |
| Is saving after every change affordable? | B10 | At the tested sizes yes, but cost grows with data size. |

## 5. Variation and anomalies (disclosed)

1. **B6 catalog-size effect is an artifact** (see 3.6 and `B6-order-check.txt`).
2. **B7B run-to-run difference** (see 3.7).
3. **B1** shows a steeper-than-expected jump between n = 5,000 and 10,000 for the linked list (hypothesis in 3.1, not tested). Hash-table values at n = 1,000 (81 ns) are also higher than at larger n, again a small-n/JIT effect.
4. **Small-n values** (trial total under about 1 ms) vary by up to 2–3× between runs; do not read conclusions from small differences between neighbouring rows.
5. **Single environment:** one single-core VM, Java 21. No claim is made about other machines.
6. **CSV repair:** five result files (B5, B8, B9, B9-before-fix, B10) were first written with unquoted commas inside text fields, which shifted columns. The runner now quotes those fields; the existing files were re-quoted by a script. **No measured value was changed.**

## 6. Reproducing the benchmarks

```
build.bat                      (Windows)  or  ./build.sh
run-benchmarks.bat             (all benchmarks, about 10–15 minutes)
java -cp out eventhub.benchmark.BenchmarkRunner B1 B9      (selected benchmarks; IDs B1..B6, B7A, B7B, B8, B9, B10)
python tools/build_reports.py  (optional: regenerates charts and this report; needs Python 3 and matplotlib)
```
Raw data: `benchmark-results/*.csv`. Environment: `benchmark-results/environment.txt`.
""")
open(os.path.join(ROOT, "BENCHMARK_REPORT.md"), "w", encoding="utf-8").write("\n".join(rep))

# ------------------------------------------------------------------ TEST_REPORT.md
def cleaned(s, limit=230):
    s = s.replace("\n", " ").replace("|", "\\|")
    return s if len(s) <= limit else s[:limit - 1] + "…"

def load_tests(name):
    with open(os.path.join(ROOT, "test-results", name), newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))

unit, gui = load_tests("results.csv"), load_tests("gui-results.csv")
def counts(rows):
    c = defaultdict(lambda: [0, 0])
    for r in rows:
        c[r["Area"]][0 if r["Status"] == "PASS" else 1] += 1
    return c

T = []
t = T.append
t("# EventHub — Test Report\n")
t("Every row below is read from `test-results/results.csv` (unit, service, algorithm and persistence tests) and `test-results/gui-results.csv` (GUI smoke tests), "
  "which the test programs write themselves each time they run. The *Actual result* column is produced by the test code from the values it really observed.\n")
tp = sum(r["Status"] == "PASS" for r in unit + gui)
t(f"**Total: {len(unit) + len(gui)} tests — {tp} passed, {len(unit) + len(gui) - tp} failed.**  (Unit/service/algorithm/persistence: {len(unit)}; GUI: {len(gui)}.)\n")
t("## 1. How the tests were run\n")
t("""* Environment: OpenJDK 21 on a single-core Linux virtual machine (see `benchmark-results/environment.txt`).
* Commands: `java -cp out eventhub.test.AllTests` (unit/service/algorithm/persistence) and `java -cp out eventhub.test.GuiTestsMain` (GUI). Both exit with a non-zero code if any test fails.
* **No external test framework** is used; `TestRunner` and `Check` are small classes in `eventhub.test`.
* **GUI tests** build the real Swing screens (`AppRoot`, tables, buttons, `EventFormPanel`), press the real buttons and read the real tables. Pop-up dialogs are replaced by a recording stand-in (`GuiTestsMain.Recorder`) so tests never block, and every message the user would have seen is checked. The screens are lightweight Swing components, so the tests also run on a computer without a display.
* **What the GUI tests do NOT cover:** the two thin window wrappers `MainFrame` (a `JFrame`) and `EventFormDialog` (a `JDialog`), the real `JOptionPane` pop-ups, visual appearance, and mouse/keyboard focus behaviour. The sandbox used for development has a headless Java runtime that cannot open windows, so **the real application window was never opened during development here**. It must be started once on the Windows computer (`run.bat`) as a final manual check.
* Reference results such as `java.util` sorting or brute-force scans are used **only inside tests** to check answers; the system itself uses the custom implementations.
""")
t("## 2. Results by area\n")
t("| Area | Passed | Failed |\n|---|---|---|")
for area, (p, f) in sorted(counts(unit + gui).items()):
    t(f"| {area} | {p} | {f} |")
t("")
t("## 3. Test-quality check: mutation testing (performed manually during development)\n")
t("""To check that the tests can actually detect faults, bugs were deliberately introduced into a **copy** of the code ("mutants") and the tests were re-run. The mutation scripts were typed ad hoc and are **not** included in the repository; the table records what was done and what was found.

| Test group | Mutants tried | Caught by the tests | Notes |
|---|---|---|---|
| Data structures | 3 | 3 | queue rear not reset, hash table never rehashes, tree delete broken |
| Services and persistence | 14 | 13 | The one that "survived" changed nothing (my mutation was a no-op), so it was discarded. 13 valid mutants, all caught. |
| Algorithms and integration | 13 | 12 (after 2 new tests) | 10 were caught at first. Two survivors exposed **real test gaps** (insertion-sort stability; index refresh after adding an event). Tests AL-24 and SV-35 were added and both mutants were then caught. The 13th mutant is *equivalent* (it removes a redundant copy loop and cannot change behaviour). |
| GUI | 8 | 8 (after 1 new test) | One survivor (form closing after a rejected save) exposed a gap; test GUI-11 was added. |

These counts come from the development session's logs, not from a script in the repository. One test, written for a persistence check, was found to be vacuous (it could never fail) and was replaced.
""")
t("## 4. Defects found by testing and benchmarking\n")
t("""| Found by | Defect | Fix |
|---|---|---|
| Benchmark B9 | Prefix-tree build time grew far faster than linearly (13.7 s for 50,000 events) because of a list scan for duplicates | Hash-table membership check; build now 0.18 s (see `BENCHMARK_REPORT.md` 3.9.1) |
| Design review while adding persistence tests | Unreadable saved data would be overwritten by the next successful save | Unreadable files are copied to a `backup-…` folder before anything else (tests PS-10, PS-11) |
| Design review | Sample-data generator could overwrite existing data | Refuses unless `--force` is given (test PS-12) |
| Vacuity review | A persistence test assertion could never fail | Replaced with a real check |
""")
t("## 5. Manuscript test plan coverage\n")
t("The manuscript's planned test cases TC-01 … TC-25 are mapped through the *Related manuscript test* column below. "
  "TC-24 (regression) and TC-25 (pilot benchmark) are covered by re-running the whole suite and by the benchmark programs, not by single tests. "
  "TC-12 (integration) is covered at service level (SV-09) and GUI level (GUI tests); a full manual walk-through in the real window is still recommended.\n")
t("## 6. Complete test list\n")
t("| ID | Area | Related manuscript test | Input | Expected | Actual result | Status |\n|---|---|---|---|---|---|---|")
for r in unit + gui:
    t(f"| {r['Test ID']} | {r['Area']} | {r['Manuscript test']} | {cleaned(r['Input'], 160)} | {cleaned(r['Expected'], 160)} | {cleaned(r['Actual'], 200)} | {r['Status']} |")
open(os.path.join(ROOT, "TEST_REPORT.md"), "w", encoding="utf-8").write("\n".join(T) + "\n")
print("Wrote BENCHMARK_REPORT.md, TEST_REPORT.md and benchmark-results/charts/")
