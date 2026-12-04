# Calendar-scoped session reads

Today and the launcher widgets no longer observe the full session history.
While the app is open, Today and both widgets share one observable read for
the current Monday–Sunday week. A widget updated independently reads just the
day or week it displays. Profile History and Study Insights still have access
to all sessions.

The query uses inclusive starts and exclusive ends derived from the device's
local day and time zone. It does not assume that every day is 24 hours.
The observed result carries its calendar period so that data loaded under one
period is not displayed under another. Resume and system clock, date, and
time-zone changes refresh the period.

Read boundaries, widget output parity, original session rows and notes, and live
Today updates are covered by Room and Compose tests. The original read-scoping
change left the schema at version 13.

A local synthetic SQLite check with 50,000 stored sessions returned 28 instead
of 50,000 rows for the same week. Fetching and materializing the results took
about 2 ms instead of 61 ms (median of nine reads on the development machine).
Both plans still scanned the table and sorted the result in that version.
This is not an Android benchmark.

## Timestamp index

Version 14 adds a descending index on `study_sessions.timestamp`. Both reads
use ascending session IDs to break timestamp ties, preserving the previous
table order for simultaneous sessions. The migration does not rewrite, remove,
or copy session rows.

A Room regression test opens a database created from the exported v13 schema.
It checks the upgraded rows, notes, goal references, and next inserted ID.
`EXPLAIN QUERY PLAN` verifies an index range search instead of a table scan and
temporary sort. Existing v11 and v12 fixtures also upgrade through the full
registered migration chain.

## Recent Study Insights

The 7- and 30-day views query SQLite for grouped counts, focus seconds, XP,
and Gold for the selected period and the preceding comparison period. The
query binds local midnight boundaries from the device's time zone rather
than treating a day as 24 hours. Summary groups retain the ordering needed
to break highlight ties, and the same subject-name rules are applied to both
recent and lifetime results.

In a synthetic local SQLite check with 50,000 rows and three recurring
subjects, the 30-day query returned 180 groups including its comparison
period, compared with 50,000 full rows before. The query plan searched the
timestamp index for each local day and grouped the matching rows. This
measures rows transferred, not device performance.

## Lifetime Study Insights

All Time reads the earliest session timestamp and summarizes the covered
period in bounded batches. SQLite returns counts, focus seconds, XP, and Gold
per local day and stored subject rather than transferring full session rows
or notes. The app builds the monthly chart from those summaries, preserving
empty months, daily targets, and highlight tie rules. All batch reads share
one database snapshot, refreshed when the sessions table changes.

The Profile overview's campaign report still reads sessions from the current
day. The lifetime summary does not modify the database schema, stored
sessions, or notes.

A synthetic SQLite check with 50,000 sessions over 2,000 days and three
recurring subjects returned 6,000 groups instead of 50,000 full rows. The
counts and total study seconds matched, and the query plan used the timestamp
index. This measures rows transferred, not device performance.

## Profile History

The History tab requests 30 sessions on its first load. Room and Paging
load 30 more at a time near the end of the visible records. The query keeps
the existing timestamp-descending, ID-ascending order, and rows use their
session IDs as stable list keys. The ViewModel caches the paging stream so
returning to History can reuse loaded pages. Note changes invalidate the
query without changing session IDs or the stored data format.

A synthetic SQLite check backed by the timestamp index returned 30 session
rows for the first page rather than 50,000 rows for the unbounded read. The
first two pages matched the corresponding portion of the old list exactly.
Room still counts records for paging, and deep offset reads can take longer
than the first page. The row counts do not measure device performance.

## Reminder totals

Daily reminders read only the day and week totals they display. SQLite sums
eligible seconds with the same local calendar boundaries instead of returning
session rows to the receiver.

References: [Room migrations](https://developer.android.com/training/data-storage/room/migrating-db-versions),
[observable Room raw queries](https://developer.android.com/reference/kotlin/androidx/room/RawQuery),
[SQLite query plans](https://www.sqlite.org/eqp.html), and
[Paging with Compose](https://developer.android.com/topic/libraries/architecture/paging/v3-paged-data).
