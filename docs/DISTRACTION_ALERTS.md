# Distraction alerts

Open **Settings → Distraction alerts**, select installed apps, and turn on
**Enable distraction alerts**. Use **Open Usage Access settings** to grant
access to Solo Studying. Notifications and both focus alert channels must
also be allowed. These controls are separate from Do Not Disturb and screen
pinning.

Start or resume a study timer. If a selected app stays in the foreground for
about five seconds after detection, Solo Studying posts a **Focus check**
notification. **Return to session** opens the timer. The warning appears at
most once per continuous visit with at least a minute between warnings while
monitoring is running. It never blocks an app or changes XP or Gold.

The quiet **Distraction alerts active** notification shows when monitoring
is running. **Turn off alerts** disables monitoring without ending the
study timer. Pausing, taking a break, or ending a timer stops monitoring.
Android controls the display and sound of alerts; Do Not Disturb can mute
them. Timing can vary by device.

## What stays on the device

Only the user's app selections and opt-in setting are saved in private
preferences. They are excluded from backups and device transfers. The app
uses recent foreground activity events only for the current study timer,
does not check events while the screen is off or locked, and does not save
an app usage history, read app content, or send app usage data anywhere.
Blank or revoked access leaves the study timer working without alerts.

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

Monitoring uses a foreground service while the timer is running. Its
`specialUse` type needs review before a Play release; emulator results do
not establish behavior on every phone. See [Android foreground service
types](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use).
