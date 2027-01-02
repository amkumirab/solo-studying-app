# Local backup and restore

Open the settings gear and choose **Backup & Restore**. **Export backup**
creates a JSON file using Android's document picker. Keep that file in a
private location: the archive is not encrypted. A file can be copied to
another device and restored without an app account or network connection.

**Choose backup to restore** opens a preview with the backup date and counts.
Confirm **Replace and restore** only if you want to replace the records and
settings on that device. The app does not merge or duplicate records when a
backup is restored repeatedly. Finish or cancel any running or paused focus
session, break, or focus cycle first. After restoring, reopen Solo Studying
from the confirmation screen.

Before each replacement the app saves and verifies one recovery copy of the
current data inside its private storage. Use **Restore previous data** to
review and recover that copy. The next replacement updates it, and uninstalling
the app removes it. For long-term protection use **Export backup**.

## What is included

Study history and notes, goals and study steps, dungeon plans, skills and their
links, quests, reward inventory and balances, and profile progress including
XP and Gold. Planner subjects, availability and accepted plan are included
alongside reminder, sound, quick start, focus and break preferences. Active
timers, transient notification events, system permissions and OS settings
are not transferred.

## Format and safeguards

Version 2 includes the Streak Freeze purchase date and the last protected
date in the profile. The app still imports version 1 archives; these have
no stored freeze or protected date. Both formats contain an identifier,
creation time, portable settings, tables and ID sequence values.
Tables and settings use fixed allowlists; table
columns are ordered alphabetically so upgraded and fresh installations use
the same layout. The app rejects invalid UTF-8, unknown versions, oversized
files (over 16 MiB), missing or duplicate records, and invalid foreign keys.
Use app exports rather than editing the internal format by hand.

Validation uses a temporary database. The live replacement and the pending
settings record share a Room transaction. The pending record is only removed
after the settings are saved. If the operation is interrupted, the next
launch finishes applying these settings before opening the main app.
An app upgrade without a supported database migration fails without clearing
the database, including in test builds.

This feature uses the [Android Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
and does not change Android's separate system backup behavior.
