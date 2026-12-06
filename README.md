# Store Schedule

Weekly staff scheduler for a convenience store. Students enter availability; a **constraint solver
(Google OR-Tools CP-SAT)** builds a schedule that is guaranteed to respect the store's hard rules.

> Status: **Phase 3 – availability.** Store hours & coverage, students fill in a month calendar, manager sees who can work when. The schedule generator is next.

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

## Run the Phase 0 solver

Requires Java 21+ and Maven.

```bash
mvn -q -pl scheduler-core exec:java
```

That solves `scheduler-core/sample-data/week-51.json` and prints the grid, hours per person and diagnostics.
Other files, with an optional time limit in seconds:

```bash
mvn -q -pl scheduler-core exec:java -Dexec.args="scheduler-core/sample-data/week-51-thursday-no-closer.json 30"
```

### Week file format

```jsonc
{
  "weekStart": "2026-12-14",                  // a Monday
  "settings": { "defaultMaxHoursPerWeek": 20, "maxHoursPerDay": 9, "maxShiftsPerDay": 2,
                "minRestHours": 11, "maxConsecutiveDays": 5, "solverTimeLimitSeconds": 10 },
  "shiftTemplates": [
    { "name": "Closing", "days": ["ALL"], "start": "17:00", "end": "22:00",
      "minStaff": 2, "maxStaff": 3, "requires": { "CLOSE": 1, "CASH_COUNT": 1, "BAKERY": 1 } }
  ],
  "employees": [
    { "id": "dana", "name": "Dana P.", "skills": ["OPEN", "CLOSE"], "coreStaff": true,
      "minHoursPerWeek": 12, "maxHoursPerWeek": null,      // null = default 20 h
      "active": true, "submitted": true,                   // submitted=false → counts as not available
      "approvedOvertimeMinutes": 0,
      "availability": { "MON": ["13:00-22:00"], "TUE": ["07:00-13:00*"] } }   // * = preferred
  ],
  "locked": [ { "employee": "dana", "shift": "THU-Closing", "assigned": true } ]  // false = keep off
}
```

Shift ids are `DAY-TemplateName`, e.g. `THU-Closing`. A range whose end is before its start crosses midnight.

## Solver model

**Variables.** `x[e][s] ∈ {0,1}`: employee *e* works shift *s*. The variable is only created when *e* is
available for the **whole** shift (touching slots are merged first), or when the manager locked *e* onto *s*.
No variable → the solver cannot choose that pair.

**Hard constraints** (never violated):

1. Availability – by construction (see above). Deactivated employees and non-responders get no variables.
2. Staffing – `minStaff ≤ Σₑ x[e][s] ≤ maxStaff`.
3. Skill coverage – for each required skill *k* with count *m*: `Σ x[e][s]` over employees with *k* `≥ m`.
   One person can cover several skills. This is what guarantees nobody without CLOSE is alone at closing.
4. No overlap – overlapping shifts: `x[e][a] + x[e][b] ≤ 1`.
5. Weekly cap – `Σ duration·x ≤ (personal max or 20 h) − approved overtime`.
6. Per day – minutes ≤ max hours per day; number of shifts ≤ max shifts per day.
7. Minimum rest – between shifts on **different days** with a gap < min rest: at most one of them.
   (Same-day shifts are limited by rule 6, so Afternoon + Closing back-to-back is allowed.)
8. Max consecutive days – in every window of *max+1* days, at most *max* working days.
9. Locks – manual assignments fixed to 1; manual removals fixed to 0.

**Objective** (minimised, integer minutes; weights in `Settings.Weights`):

| Term | Weight | Meaning |
|---|---|---|
| min-hours shortfall | 10 / min | minutes below an employee's minimum hours |
| fairness deviation | 2 / min | `|hours − fair share|`; fair share = minimum demand spread evenly ("water-filling"), core staff served first |
| preferred slot | −1 / min | reward for minutes worked inside a slot marked "preferred" |

More soft goals (split days, ideal staffing, continuity) and the relaxed-model infeasibility diagnosis come in Phase 8.

**Pre-checks** run before the solver and explain impossible weeks in plain language, e.g.
*"Thursday Closing (17:00–22:00): requires 1 × CLOSE, but nobody with CLOSE is available."*

**`HardConstraintValidator`** re-checks any schedule (solver or manual) against all hard rules, written
separately from the CP-SAT model. Every solver result in the tests, including 40 random weeks, must pass it.
