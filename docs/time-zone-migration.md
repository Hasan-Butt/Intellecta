# Moving old focus sessions to UTC

**Status: a proposal. Nothing here has been run, and the app never runs it by itself.** The app works without it: old sessions keep showing the same time as before the fix. Run it only after step 1 confirms how the old times were saved.

## What was saved until now

All times are in columns without a time zone, so the value alone does not say what it means.

| Data | Clock that was used | Needs a change? |
|---|---|---|
| `distraction_entries.logged_at` | The server | No, if the server ran in UTC. Only the display was wrong |
| Notifications, notes, documents, badges, quiz attempts, alerts | The server | No, if the server ran in UTC |
| `study_sessions`, before commit `5f52409` was deployed (27 September 2026) | The server | Yes: copy as it is |
| `study_sessions`, after it was deployed | The student's browser | Yes: convert from the student's time zone |

So `study_sessions` holds two kinds of time. Converting all rows the same way would move one half of them by 5 hours.

New sessions are written in UTC to the new columns `started_at` and `ended_at`. The old columns `start_time` and `end_time` are never written again and never changed. For a session that has only the old columns, the app reads them as the student's local time, which is what the pages showed before.

## Step 1: confirm the time zones (read-only)

1. In Railway, check that the backend has no `TZ` variable and no `-Duser.timezone` option. Then it ran in UTC.
2. Ask the team if anyone ever ran the backend on their own computer against the production database. Rows from such a run hold that computer's time.
3. Run this query. A badge is saved by the server in the same second in which a session ends, so the difference between the two shows which clock the session used.

```sql
SELECT round(extract(epoch FROM s.end_time - a.earned_at) / 900) * 15 AS minutes_ahead_of_server,
       count(*) AS sessions, min(s.id) AS first_id, max(s.id) AS last_id,
       min(s.end_time) AS first_end, max(s.end_time) AS last_end
FROM study_sessions s
JOIN achievements a ON a.user_id = s.user_id
WHERE abs(extract(epoch FROM s.end_time - a.earned_at)) < 14 * 3600
  AND abs(extract(epoch FROM s.end_time - a.earned_at)
          - round(extract(epoch FROM s.end_time - a.earned_at) / 900) * 900) < 5
GROUP BY 1
ORDER BY 2 DESC;
```

Expected: many rows at `0` up to late September, and many at `300` (5 hours, Pakistan) after that. A few single rows with other values are coincidence. **If the result looks different, stop: the table above is wrong for this database.**

4. Find the first session of the second kind. Take the time at which Vercel put commit `5f52409` live and look at the sessions around it. Its id is `FIRST_BROWSER_ID` below. An id is used because the two kinds of time cannot be compared with each other.

```sql
SELECT id, user_id, start_time, end_time FROM study_sessions
WHERE start_time BETWEEN '2026-09-26' AND '2026-09-29' ORDER BY id;
```

5. Count the students whose time zone is not known yet. It is saved the next time they open the app, so it is best to wait a week or two after the release.

```sql
SELECT u.time_zone, count(DISTINCT u.id) AS students, count(*) AS sessions
FROM study_sessions s JOIN users u ON u.id = s.user_id
WHERE s.started_at IS NULL GROUP BY 1 ORDER BY 3 DESC;
```

## Step 2: back up

```sql
CREATE TABLE study_sessions_before_utc AS SELECT * FROM study_sessions;
```

## Step 3: fill the new columns

Replace `FIRST_BROWSER_ID`. `Asia/Karachi` is used for students without a known time zone; change it if that is wrong for them. Check the numbers of step 4 before `COMMIT`, or use `ROLLBACK`. Running it twice is harmless.

```sql
BEGIN;

UPDATE study_sessions s
SET started_at = CASE WHEN s.id < FIRST_BROWSER_ID THEN s.start_time
                      ELSE s.start_time AT TIME ZONE COALESCE(u.time_zone, 'Asia/Karachi') AT TIME ZONE 'UTC' END,
    ended_at = COALESCE(s.ended_at,
                 CASE WHEN s.id < FIRST_BROWSER_ID THEN s.end_time
                      ELSE s.end_time AT TIME ZONE COALESCE(u.time_zone, 'Asia/Karachi') AT TIME ZONE 'UTC' END)
FROM users u
WHERE u.id = s.user_id AND s.started_at IS NULL AND s.start_time IS NOT NULL;
```

## Step 4: check

```sql
-- Both must be 0.
SELECT count(*) FROM study_sessions WHERE started_at IS NULL AND start_time IS NOT NULL;
SELECT count(*) FROM study_sessions
WHERE end_time IS NOT NULL AND ended_at - started_at <> end_time - start_time;

COMMIT;
```

The second number can be above 0 for sessions that ran while a country changed its clocks. Pakistan does not do that.

Sessions from before 27 September then show 5 hours later than now. That is correct: they were the ones that showed the wrong time.

## Undo

The old columns are still there, so clearing the new ones brings back the state before step 3:

```sql
UPDATE study_sessions
SET started_at = NULL, ended_at = CASE WHEN end_time IS NULL THEN ended_at END
WHERE start_time IS NOT NULL;
```

## If the server did not run in UTC

Then the times in the other tables need the same kind of conversion, from the server's time zone. Do not run the steps above; write a new proposal with the result of step 1.

## Not covered

`users.last_study_date` is a day without a time, and it was counted by the server's days. A student whose last session before the release was between 00:00 and 05:00 in Pakistan has the day before in it, and can lose a streak once. The right day cannot be worked out for every student, so nothing is changed.
