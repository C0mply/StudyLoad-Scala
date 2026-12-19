# StudyLoad

StudyLoad is a Scala command-line program that groups estimated assignment hours by deadline, flags weeks that exceed a study budget and lists open tasks in the order to review them.

**Andrew Galashin**  
Functional Programming Final Project, TSI

## Run the sample

Requires JDK 17 or 21 and sbt. From this directory:

    sbt "run examples/tasks.csv 2026-12-07 2026-12-20 16"
    sbt "Test / runMain studyload.Checks"

The first argument is a UTF-8 CSV. The next two arguments are inclusive dates in YYYY-MM-DD format, followed by the weekly limit in hours. The sample is synthetic and uses a fixed date range for reproducible output.

On the prepared Windows machine, run `pwsh -File Run.ps1` for the demo or `pwsh -File Run.ps1 -Check` for the checks. The local script can reuse the existing Scala JARs, or you can set `SCALA_JARS` to a directory containing the Scala 2.13.16 compiler, library and reflect JARs. Set `JAVA_HOME` if needed.

## CSV format

```csv
id,course,title,due,hours,priority,status
DB-01,Databases,Schema draft,2026-12-08,4.5,medium,open
```

- IDs must be unique and can contain ASCII letters, digits, hyphens and underscores.
- Hours and the limit must be positive decimals with up to two fractional digits and four digits before the decimal point.
- Priority is high, medium or low. Status is open or done. Both are case-insensitive.
- Double-quoted CSV fields support embedded commas and doubled quotes. Each record occupies one line.
- A malformed file produces line-numbered errors on standard error and exit code 2. No partial report is printed.

## How to read the report

- Open tasks due in the window contribute their estimates to Monday-starting weeks and the busiest due date.
- Overdue open tasks enter the queue but are excluded from the weekly totals. Completed tasks and tasks due after the window are counted separately.
- A week is overloaded only if its total exceeds the limit. The limit applies unchanged to partial weeks. Weeks without deadlines do not appear.
- The queue sorts by earliest due date, then higher priority, larger estimate and ID. A busiest-day tie goes to the earlier date.
- Estimated hours are attributed to the due date. Use the report to spot deadline pressure. It does not allocate work across study sessions.

## Functional design

The CLI owns file and console I/O. The parser and analyzer return immutable values and can be called without a filesystem. An `Either` carries validation results, `Option` represents the busiest day when present, and `partition`, `groupBy`, `foldLeft` and `sortBy` turn tasks into a deterministic report. The only runtime dependency is the Scala standard library.

The sample run recorded in [examples/demo-output.txt](examples/demo-output.txt) has 18.5 hours in the week starting 7 December, 2.5 hours above the limit, and 14 hours the following week. The [verification output](examples/checks-output.txt) records 15 passing checks.
