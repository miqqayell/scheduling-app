# Store Schedule

Weekly staff scheduler for a convenience store. Students enter availability; a **constraint solver
(Google OR-Tools CP-SAT)** builds a schedule that is guaranteed to respect the store's hard rules.

> Status: **Phase 5 – edit and publish.** The manager adjusts the generated draft by drag and drop or per day, asks people for availability or an extra shift, and publishes (or unpublishes) the week; staff see their shifts in their calendar. Overtime comes next.

## Modules

| Module | What | Depends on |
|---|---|---|
| `scheduler-core` | Solver, pre-checks, `HardConstraintValidator`, JSON loader, CLI. Plain Java 21, **no Spring, no DB**. | OR-Tools, Jackson |
| `scheduler-app` | Spring Boot 4.2 web app: Thymeleaf + htmx + Bootstrap, Spring Security, JPA, Flyway, PostgreSQL 16 | `scheduler-core` |

Spring Boot 4.2 is used instead of 3.x because the 3.x line stopped receiving free updates in June 2026.

## Run the web app locally

Requires Docker.

```bash
cp .env.example .env        # then set ADMIN_EMAIL and ADMIN_PASSWORD (10+ characters)
docker compose up -d --build
```

| What | Where |
|---|---|
| App | http://localhost:8090 (log in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`) |
| Demo team (dev only) | e.g. `nina.kowalski@demo.local`, password = `DEMO_PASSWORD` from `.env` |
| Mailpit (all emails the app sends in dev) | http://localhost:8025 |
| PostgreSQL | `localhost:5440`, database/user `scheduler` |

Ports can be changed in `.env` (`APP_PORT`, `DB_PORT`).

To run the app from the IDE instead: `docker compose up -d db mailpit`, then start `SchedulerApplication`
with profile `dev` and the variables from `.env`.

### Environment variables

| Variable | Purpose |
|---|---|
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | First admin account, created on startup if it does not exist |
| `APP_BASE_URL` | Public URL, used in invite and password links |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | PostgreSQL connection |
| `MAIL_MODE` | `smtp` (default) or `log` (print emails to the console) |
| `MAIL_FROM`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_STARTTLS` | Outgoing mail (e.g. Brevo: `smtp-relay.brevo.com`, 587, auth + starttls) |
| `COOKIE_SECURE` | `true` behind HTTPS |

## Tests

```bash
mvn test
```

The web app tests start PostgreSQL in Docker with Testcontainers, so Docker must be running.
Build with JDK 21–25 (`export JAVA_HOME=$(/usr/libexec/java_home -v 21)` on macOS).

## Run the schedule generator from the command line

Requires Java 21+ and Maven.

```bash
mvn -q -pl scheduler-core exec:java
```

That solves `scheduler-core/sample-data/week-51.json` and prints each day's shifts, a coverage line
(people per half hour, `!` = not covered), hours per person and notes. Other files, with an optional time limit:

```bash
mvn -q -pl scheduler-core exec:java -Dexec.args="scheduler-core/sample-data/week-51-no-opener-thursday.json 30"
```

Any week from the app can be downloaded on its week page (*Download the generator input*) and run the same way.

### Week file format

```jsonc
{
  "weekStart": "2026-12-14",                              // a Monday
  "settings": { "slotMinutes": 30, "minShiftHours": 3, "maxShiftHours": 8.5,
                "usualMinShiftHours": 5, "usualMaxShiftHours": 7, "maxHoursPerWeek": 20, "maxHoursPerDay": 9,
                "minRestHours": 11, "maxConsecutiveDays": 5, "timeLimitSeconds": 10 },
  "openingSkill": "OPEN", "closingSkill": "CLOSE",
  "skills": { "OPEN": "Open the store", "CLOSE": "Close the store" },
  "days": {
    "MON": { "hours": "05:30-21:00", "needs": ["05:30-21:00 1"] },
    "SAT": { "hours": "06:30-21:00", "needs": ["06:30-21:00 1 BAKERY", "11:00-15:00 2"] }
      // always someone who can do the bakery, and 2 people at lunch
  },
  "employees": [
    { "id": "nina", "name": "Nina K.", "skills": ["CLOSE"], "coreStaff": true, "minHoursPerWeek": 12,
      "availability": { "MON": ["15:00-"], "TUE": ["-14:00*"], "SAT": ["all"] } }
      // "15:00-" = from 15:00 until closing, "-14:00" = from opening, "all" = whole day, "*" = preferred
      // "active": false / "submitted": false exclude someone
  ],
  "locked": [ { "employee": "nina", "day": "TUE", "from": "05:30", "to": "11:00" } ],  // fixed by hand
  "daysOff": [ { "employee": "nina", "day": "WED" } ]                                  // removed by hand
}
```

## Solver model

The store is open from opening to closing time (per weekday, changeable for one week). Each day is cut into
blocks of `slotMinutes` (30 min). Shifts are **not** fixed templates: the solver cuts one shift per person per day
out of their availability.

**Variables.** `w[e][d][t] ∈ {0,1}`: person *e* works block *t* on day *d*. A variable only exists for blocks inside a
person's availability, and only inside an availability window that is at least the minimum shift long. No variable
→ the solver cannot plan that block, which is how availability is guaranteed.

**Hard rules** (never broken):

1. Availability – by construction. Deactivated people and people who did not fill in availability get no variables.
2. One continuous shift per day – `start[t] ≥ w[t] − w[t−1]`, `Σ start ≤ 1`.
3. Shift length – `minShift ≤ minutes ≤ min(maxShift, max hours per day)` on days the person works.
4. Weekly cap – `Σ minutes ≤ (personal max or 20 h) − approved overtime`.
5. Minimum rest – any block late on day *d* and early on day *d+1* closer than the minimum rest: at most one.
6. Max days in a row – in every window of *max+1* days, at most *max* working days.
7. Shifts fixed by the manager are kept exactly, even if they break rule 1–6 (the manager confirmed that). Someone the
   manager removed from a day is not planned on that day again.

**Coverage** (what the store needs): every block needs at least the number of people from *Store hours & coverage*
(base number plus busy times), and someone with the right skill when a busy time asks for one (e.g. the bakery); the first block needs someone with the opening skill, the last someone with the
closing skill. These are soft with a very high cost, so when a week is impossible the solver still delivers the best
possible schedule and the gaps are reported in plain words instead of failing.

**Objective** (minimised, per minute):

| Term | Weight | Meaning |
|---|---|---|
| uncovered | 100 | people missing in a block, a missing skill (e.g. bakery), and missing opener / closer |
| min-hours shortfall | 10 (settings) | minutes below a person's minimum hours |
| short shift | 8 | minutes below the usual shift length (5 h) |
| long shift | 2 | minutes above the usual shift length (7 h) |
| fairness deviation | 2 (settings) | `|hours − fair share|`; fair share = demand spread evenly over everyone available |
| more people than needed | 2 | avoids planning extra people |
| preferred time | −1 (settings) | reward for minutes inside a slot marked preferred |

**Pre-checks** explain impossible times before solving, e.g.
*"Thursday 17: nobody who can open (Open the store) is available at 05:30."*

**`HardConstraintValidator`** and **`CoverageCheck`** re-check any schedule (from the solver or edited by hand)
independently of the CP-SAT model. Every solver result in the tests, including 25 random weeks, must pass them.
