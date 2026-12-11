# Distraction alerts

Open **Settings → Distraction alerts**, select installed apps, and turn on
**Enable distraction alerts**. Use **Open Usage Access settings** to grant
access to Solo Studying. Notifications and both focus alert channels must
also be allowed. These controls are separate from Do Not Disturb and screen
pinning.

Start or resume a study timer. If a selected app stays in the foreground for
about five seconds after detection by default, Solo Studying posts a **Focus check**
notification. **Return to session** opens the timer. The warning appears at
most once per continuous visit with at least a minute between warnings while
monitoring is running. The warning itself never blocks an app or changes XP
or Gold.

On Android 8 or later, turn on **Show a centered warning** and use
**Allow display over other apps** to grant the optional Android permission.
The popup appears over the selected app while the timer is running.
**Back to studying** opens the focus screen and leaves the timer running.
**Stop timer** opens Solo Studying and ends the session using the same
save-progress path as the timer notification. **Dismiss** leaves the timer
running without switching apps. If the permission is off or Android rejects
the popup, the regular notification still works. Android may hide popups
over protected screens.

Open **Warning and history settings** to change the delay to **As soon as
detected**, **5 seconds**, **10 seconds**, or **30 seconds**. The first option
means the next detection poll, not an instantaneous system event. The cooldown
still applies. Feedback can be **Default**, **Silent**, **Sound**, **Vibration**,
or **Sound and vibration**. Default leaves the popup quiet; selecting audio or
vibration explicitly also sends a notification using that feedback. Android
controls channel settings and respects system sound, vibration and Do Not
Disturb settings. The app does not force any feedback.

The quiet **Distraction alerts active** notification shows when monitoring
is running. **Turn off alerts** disables monitoring without ending the
study timer. Pausing, taking a break, or ending a timer stops monitoring.
Android controls the display and sound of alerts; Do Not Disturb can mute
them. Timing can vary by device.

## What stays on the device

**Record distraction statistics** is off by default and separate from the
warning itself. With it enabled, the Session Summary shows detected visits,
estimated foreground time and the most frequently detected apps. Detected
visits can include brief app switches that do not trigger a warning. **Distraction
history** offers totals and the top apps for the last 7 or 30 days. It groups
observations by the local day the timer expired or the session was saved early. It does not show
the times each app was opened. **Clear history** also clears statistics collected
so far in any running session; it does not affect study records or rewards.
The observation interval spanning a change to recording or app selection, or
a history clear, is not added to the report.

The only retained activity data is counters and estimated time for selected
app identifiers: the current session's totals and up to 90 days of daily
totals. Older days are pruned on read or when saving a session. The monitor
looks at recent foreground events only during eligible study timers and skips
queries with the screen off or locked. Permissions, process stops and Android
background restrictions can leave gaps. These are estimates, not a measure of
concentration; nothing is subtracted from recorded study time, XP or Gold.
No app contents, messages, screenshots or keystrokes are collected. Settings
and statistics stay on the device and are excluded from Solo Studying backups,
Android backups and device transfers. Revoking access leaves the study timer
working.

## Device checks

- Start with notifications allowed but Usage Access denied. The study timer
  should still work, and there should be no monitoring notification.
- Grant access, select an app, and start a focus timer. Briefly open a
  selected app and return; there should be no warning. Then stay in a
  selected app until the warning appears. Open **Return to session**.
- Pause from the timer notification and reopen the selected app. Check that
  no warning appears. Resume from the timer notification and test again.
- Finish the timer or take a break. No monitoring notification should remain.
  Repeat with access revoked and with **Turn off alerts**.
- With both settings and permissions enabled, start a timer and stay in a
  selected app. Check that the warning is centered. Tap **Back to studying**
  and verify the timer is still running. In another session tap **Stop timer**
  and verify that the timer stops and studied time is saved. Check that
  **Dismiss** does not end the session.
- Revoke display-over-other-apps permission and repeat. Expect a **Focus
  check** notification instead of the popup. Confirm there is no popup
  over an unselected app or when the screen is locked.
- Compare **As soon as detected** and **30 seconds**. Confirm that switching
  apps before the delay ends suppresses the warning. Check **Silent** and
  **Vibration** on a phone in normal, silent and Do Not Disturb modes.
- With recording on, visit selected and unselected apps, pause and resume,
  then save the session. Check the summary, the 7-day and 30-day totals, and
  the clear confirmation. Repeat with recording off: alerts should still
  work, but the new session should not add to the report.

Monitoring uses a foreground service while the timer is running. Its
`specialUse` type needs review before a Play release; emulator results do
not establish behavior on every phone. See [Android foreground service
types](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use).
The monitor reads one short incremental event window at most once every two
seconds while the device is interactive. It skips the query and checks less
frequently while the screen is off or locked. This is intentionally bounded
work; actual battery impact and delivery on vendor-modified Android builds
need physical-device checks.
