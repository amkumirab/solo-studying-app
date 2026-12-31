# Study reports

In **Profile → Overview**, open **Study report** under **Study Insights**.
Choose **Week**, **Month**, or **Year** to review recorded time and active days.
The first two views break down time by day, the yearly view by month.
Use the arrows to browse past periods. Each tab keeps its own selection.
Weekly history starts at the first recorded session or the first session in
the saved plan, whichever is earlier. Monthly and yearly history start at the first
recorded session.

**Week:** Completed weeks compare all seven days. The current week compares from Monday
through today against the same weekdays of the previous week. For example, on
Wednesday the report compares Monday–Wednesday to the previous
Monday–Wednesday. Today's total may still grow. An active day has a positive
amount of recorded study time.

**Planned vs. recorded:** The Week tab also compares scheduled focus in the
currently saved study plan with the time actually recorded on the same dates.
Breaks are not included. The current week includes today's scheduled time but
not later days. Choose **Show daily plan** to see how individual days compare.
If the saved plan has no sessions in the selected week, there is no baseline
to compare against. Replacing or removing a plan does not preserve a historical
copy of that plan in the report.

**Month:** The selected calendar month shows its full recorded total through
today or its last day, whichever comes first. The comparison uses only dates
present in both ranges. For example, December 1–15 compares with November
1–15. A complete March compared with a 28-day February uses days 1–28 for
the difference; March 29–31 still count in the March total and appear with
no counterpart in the daily breakdown.

**Year:** The current year runs from January 1 through today. On March 10, for
example, both columns end on March 10, so neither includes the rest of March.
Past years cover all twelve months. February 29 counts toward the recorded
totals, active days and February row, but not the change between years.
If there is no recorded study on comparable dates in the previous year, the
report shows a message instead of claiming an increase. A dash means the
previous year is outside the saved history.

The report assigns each session to its recorded date in the device's time zone,
as the study calendar does. Unlike the planner's weekly report, it does not
assign session credit to a planned slot. Reviewing past periods does not change
any sessions or plans.

## Distraction activity

In **Week** or **Month**, choose **Show daily distractions** to see visits
to selected apps and estimated time during finished, monitored sessions.
The two columns pair the same weekdays across weeks or the same day numbers
across months. Dates with no observations on either side are omitted.

- **0 visits** means monitoring recorded no visits that day.
- **No data** means there is no saved observation for that date.
- **No matching date** means the previous month was shorter.

Each total includes all observed days in its displayed range. Only pairs
with observations on both sides count toward the change. For example, a
visit on March 31 counts in March but cannot be compared with February.
For a month in progress, the previous range stops at the same day number
or the end of that month, whichever comes first.

Only the last 90 days are available. Earlier versions did not save days
with zero visits. Recording is optional and local; see
[distraction alerts](DISTRACTION_ALERTS.md). These estimates do not measure
concentration or affect study time, rewards or the timer.

## Study consistency

Each report shows two rates for the selected period, starting no earlier
than your first saved session and ending no later than today.

- **Active days** counts dates with any recorded study time, including rest
  days, out of all tracked dates.
- **Daily goals met** counts dates when your total study time reached that
  weekday's target. Only days with a positive target count. For example,
  studying 90 minutes on Monday and none on Tuesday meets one of two
  45-minute targets, even though the total is 90 minutes.

Both periods use the **current** weekday targets in your profile. Changing a
target updates the rates for past periods without changing your sessions.
These targets are independent of focus blocks in the planner.

**Compare periods** shows the previous rate followed by the selected rate.
The comparison only includes dates covered by both periods: matching
weekdays for weeks, day numbers for months, and month/day pairs for years.
February 29 stays in its own year's summary. On matching dates the number
of daily goals can differ, since the weekdays can differ. The button appears
once there are matching dates in your history.

## Study Insights recap

The **Study Insights** card uses rolling windows, not the calendar periods in
**Study report**. **7 days** and **30 days** include today and compare with
the preceding 7 or 30 local dates. Today's time can still change. **All time**
uses the full saved history through today without a comparison.

An active day is a date with positive recorded time. For example, going from
2 hours on 2 days to 2 hours 30 minutes on 3 days adds 30 minutes (+25%),
while the average per active day falls from 1 hour to 50 minutes. Several
sessions on the same day count as one active day. **Per session** divides
the total by saved sessions instead.

The card only shows a percentage change when both periods have recorded
time. It omits percentages that would round a difference to zero or a
partial decrease to 100%. The chart's target percentage compares total
time with the sum of daily targets, not the number of daily goals met.
These numbers describe saved study time, not attention or productivity.

## Study patterns

In **Profile → Overview → Study Insights**, select a range and open **Patterns**.
The 7-day and 30-day ranges include today. **All time** uses the entire saved
history through today. Only sessions with positive recorded time count.

- **Weekdays** adds up the time recorded on each day of the week. Two Monday
  sessions of 20 and 40 minutes contribute one hour to Monday.
- **Hours** counts sessions by the local hour they were saved. A session
  saved at 18:20 adds one entry to 18:00–18:59, regardless of its duration.
  Hours without saves are omitted. Equal peaks share the highlight.

The timestamp marks when a session was saved, including partial sessions
and manual completions. It cannot tell when every minute was studied or
how focused you were.

## Subjects and skills

Select **7 days**, **30 days** or **All time** in **Study Insights**, then
choose **Subjects & skills** below the chart.

**Subjects** shows recorded time and session counts, highest time first.
The 7- and 30-day views include today and compare each subject with the
preceding 7 or 30 local calendar days. Subjects studied only in the previous
period still appear. **All time** shows totals through today without a comparison.

- Goal sessions stay together across renames and study steps. The report
  uses the linked planner subject name when available, then the current
  goal name or the latest recorded title in the report. The overview's
  **Top subject** highlight uses saved titles, so its grouping can differ.
- Goal bars show the current goal counter and target, independent of the
  selected period. Removing a goal does not remove its recorded time.
- Free study and unlinked sessions are grouped separately by saved title.
  Sessions with no recorded time do not count.

**Skills** lists the closest unfinished targets first, followed by mastered
skills. The totals come from saved skill progress, not the subject rows.
Session history does not identify the trained skill, so changing the date
range never changes the skill totals.
