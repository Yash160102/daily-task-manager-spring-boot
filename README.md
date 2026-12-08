# Daily Task Manager — Spring Boot version

The real, deployable version of the Daily Task Manager prototype
(Muse artifact `daily-task-manager`). Same features, but with real
accounts: **every user sees only their own tasks, trackers and
reminders.** One user's data can never leak to another user.

## Stack

- Java 21, Spring Boot 3.3, Spring Security, Spring Data JPA
- JWT authentication, BCrypt password hashing
- MySQL (production profile) / H2 in-memory (default, zero setup)
- React + Vite frontend in `frontend/` (login/register, My Day, Kanban, Trackers, Overdue, Reminders)
- Docker Compose for MySQL (`docker-compose.yml`)
- Maven, JUnit 5 + MockMvc

## What it does

- **Auth** — register / login with email + password, JWT (`POST /api/auth/register`, `POST /api/auth/login`)
- **Tasks** — CRUD, statuses TODO / STARTED / ON_HOLD / COMPLETED / CANCELLED, priorities LOW / MEDIUM / HIGH / URGENT, category, date, due time, time estimate, daily recurring, reminder lead time (off / 0 / 15 / 30 / 60 min, default 30). `GET /api/tasks/day?date=YYYY-MM-DD` with stats, `GET /api/tasks/week`, search/filter.
- **Sub-tasks** — checklist inside a task: add / tick / remove, progress like `2/4 sub-tasks`, deleted with the task, copied on rollover.
- **Trackers** — multi-day progress trackers, e.g. the 14-day tracker with 6 items a day (Slept 7–9 hours, Got outdoor daylight, Completed my walk, Took movement breaks, Ate regular balanced meals, Practised gaming/coordination 10 min). Day strip 1–N, per-day ticks, per-day and overall progress. `GET /api/trackers/example` returns the pre-filled example. Trackers are separate from daily tasks and stats.
- **Overdue** — `GET /api/tasks/overdue` (past due, not completed/cancelled, oldest first, `"overdue by 2 days"`). One-tap decisions: do today, move to tomorrow, pick a date, mark done late, drop it, still-relevant check after 3+ days. Today's progress ring scores **only today's own tasks**; overdue is counted separately. A morning summary shows missed tasks from yesterday.
- **Reminders — Email only** — a `@Scheduled` check every 5 minutes finds tasks whose reminder time arrived, sends an email, and marks `reminder_sent_at` so it never fires twice. Settings + activity log: `GET/PUT /api/reminders/settings`, `GET /api/reminders/log`.
- **Daily rollover** — `@Scheduled` at 00:05, plus manual `POST /api/tasks/rollover` ("Run Daily"). Carries unfinished tasks from yesterday to today (keeps the original due date), clones daily recurring tasks, never duplicates on re-run, never moves completed/cancelled tasks.

## Per-user data isolation (the core requirement)

- Every task, sub-task, tracker, reminder setting and reminder log row carries a `user_id`.
- The owner is **always taken from the JWT, never from the request body**.
- Every repository query is filtered by that user id.
- Fetching, updating or deleting another user's task/tracker returns **404** (not 403), so a user cannot even tell whether another user's row exists by guessing its id.
- This is covered by tests: `ownerIsolation()` in `DailyTaskManagerIsolationTest` — user B gets an empty day list and 404s for user A's task and tracker.

## Run it (no setup — H2)

```bash
cd daily-task-manager-spring-boot
mvn spring-boot:run
```

The API runs on `http://localhost:8080` with an H2 in-memory database.

## Run it with MySQL (Docker Compose)

```bash
docker compose up -d db
DB_USERNAME=taskuser DB_PASSWORD=taskpass \
  mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

Or with a MySQL you already run yourself:

```bash
# CREATE DATABASE taskdb CHARACTER SET utf8mb4;
DB_USERNAME=root DB_PASSWORD=yourpassword \
  mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

## Run the React frontend

```bash
# Terminal 1: the API (from the project root)
mvn spring-boot:run

# Terminal 2: the frontend
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`, register, and add a task. The frontend stores the JWT in localStorage and sends it on every API call. It is responsive (mobile + PC), uses the header "+ Add Task" button only — there is **no floating + button**, because the prototype's floating button covered card text on mobile — and buttons have a 40px minimum height.

## Try it with curl

```bash
# 1. Register (returns a JWT token)
curl -X POST localhost:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"name":"Yash","email":"yash@example.com","password":"secret123"}'

# 2. Use the token for every later call
TOKEN=<paste the token>

# 3. Create a task for today, then list today
curl -X POST localhost:8080/api/tasks \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"title":"Study Spring Boot","date":"2026-12-07","dueTime":"18:00","priority":"HIGH","reminderLeadMinutes":30}'
curl "localhost:8080/api/tasks/day?date=2026-12-07" -H "Authorization: Bearer $TOKEN"

# 4. Add a sub-task, tick it, and check progress
curl -X POST localhost:8080/api/tasks/1/subtasks \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"title":"Read one chapter"}'
```

## Tests

```bash
mvn test
```

7 tests in `src/test/java/com/yash/dailytasks/service/DailyTaskManagerIsolationTest.java`:
auth register/login (+ wrong password rejected, no token rejected), task CRUD + status change, sub-task progress (4 steps, tick 1 → 1/4), tracker day independence (tick Day 1 only, Day 2 stays 0), rollover idempotency (carry 1 unfinished task, second run carries 0), **owner isolation** (user B: empty list + 404 on get/update/delete of user A's task and tracker), overdue label + reschedule to tomorrow.

## API endpoints

| Method | Endpoint | What it does |
|---|---|---|
| POST | `/api/auth/register` | Register, returns JWT |
| POST | `/api/auth/login` | Login, returns JWT |
| POST | `/api/tasks` | Create task |
| GET | `/api/tasks/day?date=` | Tasks + stats for a day |
| GET | `/api/tasks/today` | Today's tasks + stats |
| GET | `/api/tasks/week` | 7-day summary |
| GET | `/api/tasks/search?q=&status=` | Search / filter your tasks |
| GET | `/api/tasks/overdue` | Your overdue tasks |
| GET / PUT / DELETE | `/api/tasks/{id}` | Get / update / delete one task (owner only) |
| PATCH | `/api/tasks/{id}/status` | Change status |
| POST | `/api/tasks/{id}/subtasks` | Add a sub-task |
| PATCH | `/api/tasks/{id}/subtasks/{subId}/toggle` | Tick / untick a sub-task |
| DELETE | `/api/tasks/{id}/subtasks/{subId}` | Remove a sub-task |
| POST | `/api/tasks/{id}/reschedule` | `do_today` / `tomorrow` / `pick_date` / `done_late` / `drop` / `still_relevant` |
| POST | `/api/tasks/rollover` | Manual daily rollover ("Run Daily") |
| GET / POST | `/api/trackers` | List / create trackers |
| GET | `/api/trackers/example` | The pre-filled 14-day example |
| GET / DELETE | `/api/trackers/{id}` | Get / delete a tracker |
| PATCH | `/api/trackers/{id}/days/{day}/items/{itemIndex}` | Tick / untick one checklist item for one day |
| GET / PUT | `/api/reminders/settings` | Reminder email + on/off |
| GET | `/api/reminders/log` | Recent reminder dispatches |
| POST | `/api/reminders/check` | Run the reminder check now |

## Reminders: what works where (read this before deploying)

Reminders are sent by the **server**, not by the browser tab — that is the whole point, because users add a task and close the site. A scheduled job runs every 5 minutes.

- **Email** needs SMTP env vars, e.g. for Gmail (use an app password, never your real password):
  `SPRING_MAIL_HOST=smtp.gmail.com SPRING_MAIL_PORT=587 SPRING_MAIL_USERNAME=you@gmail.com SPRING_MAIL_PASSWORD=<app-password>`
  Without them, email dispatch is logged as `NOT_CONFIGURED` and nothing is sent.
- Reminders are email only: there is no browser notification channel. Set your email and turn email reminders on in the Reminders panel, create a task due in ~10 minutes, and check the reminder email arrives (and the log in the Reminders panel shows `EMAIL · SENT`).

## Deploy it live (Render backend + MySQL, Vercel frontend)

The project is deployment-ready, but **not live yet** — the last steps need your GitHub and Render/Vercel accounts. No Docker is installed on this machine, so the Dockerfile and `render.yaml` are prepared but not built/tested live here.

### 1. Put the code on GitHub

```bash
cd daily-task-manager-spring-boot
git init
git add .
git commit -m "Daily Task Manager — Spring Boot"
# Create an empty repo on github.com first, then:
git remote add origin https://github.com/<your-username>/daily-task-manager-spring-boot.git
git branch -M main
# Upload the code: in Eclipse, right-click the project → Team → Share Project, then upload it to the new repo (or use GitHub Desktop).
```

### 2. Deploy the API + MySQL on Render (free tier)

1. Go to render.com, sign in, click **New → Blueprint**.
2. Connect the GitHub repo. Render reads `render.yaml` and creates `dailytasks-api` (Docker, from `Dockerfile`) and `dailytasks-mysql` (MySQL 8.4 with a persistent disk).
3. Wait for both to show as live. The API URL will look like `https://dailytasks-api.onrender.com`. Note it down.
4. The blueprint already sets `SPRING_PROFILES_ACTIVE=mysql`, the MySQL URL, and generates `MYSQL_PASSWORD` / `JWT_SECRET` once for both services. Never put the dev JWT secret from `application.properties` into a live deployment.
5. For reminders, add on `dailytasks-api` → Environment: `SPRING_MAIL_HOST`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`. Then redeploy.

Note: Render's free web service sleeps after inactivity, so the first request after a pause can take ~30–60 seconds to wake up. The reminder scheduler runs inside the web service, so on the free tier reminders can be delayed while the service is asleep — that is a free-tier limit, not a bug.

### 3. Deploy the frontend on Vercel

1. Go to vercel.com, **Add New → Project**, import the same GitHub repo.
2. Set **Root Directory** to `frontend`.
3. Add an environment variable: `VITE_API_URL` = `https://dailytasks-api.onrender.com` (your real Render URL, no trailing slash).
4. Deploy. The frontend URL will look like `https://daily-task-manager-frontend.vercel.app`.

### 4. Connect the frontend to the API (CORS)

Back on Render, open `dailytasks-api` → Environment, and set:

```
FRONTEND_URL=https://daily-task-manager-frontend.vercel.app
```

Use your real Vercel URL. Then redeploy `dailytasks-api`. Without this, the browser blocks the frontend from calling the API.

### 5. Test the live site

Open the Vercel URL, register **two** users, add a task as user 1, and check user 2 cannot see it (their day list is empty). Then add a task with a due time 10 minutes away and check the reminder email arrives.

## Project structure

```
src/main/java/com/yash/dailytasks/
  controller/   AuthController, TaskController, TrackerController, ReminderController
  service/      AuthService, TaskService, TrackerService, ReminderService, RolloverScheduler
  entity/       User, Task, SubTask, Tracker, TrackerEntry, ReminderSettings, ReminderLog
  repository/   One Spring Data JPA repository per entity — every task/tracker query is scoped by user id
  security/     JwtService, JwtAuthenticationFilter, CustomUserDetailsService
  config/       SecurityConfig (stateless, JWT, /api/auth/** public, CORS inline)
  dto/          Request/response records with Bean Validation
  exception/    Typed exceptions; missing AND other-user rows both return 404
frontend/       React + Vite (login, My Day list + Kanban, subtasks, Trackers, Overdue, Reminders)
```

## Known pitfalls (learned from the Banking project)

1. **CORS must be inline in the security filter chain**, not a separate `CorsConfigurationSource` bean — Spring MVC already registers one, so injection by type becomes ambiguous and startup fails.
2. **`@PathVariable` names must be explicit** — e.g. `@PathVariable("id")` — so the API works even without the `-parameters` compiler flag.
3. **Jackson is pinned to 2.17.2** (Spring Boot 3.3's version) by `resolve-deps.py`; jjwt's older transitive Jackson 2.12 would otherwise win by proximity and break Spring Boot 3.3.

## Verification done here (and what was NOT verified here)

- `mvn test` **did not run here**: in this sandbox, Maven Central downloads are blocked for Java processes (direct TCP denied; curl works). The equivalent was run instead: dependencies were fetched with curl via `resolve-deps.py` (106 artifacts, 0 missing), main + test code compiled cleanly with `javac`, and all **9 JUnit tests passed** via the JUnit Platform Console runner. On your own machine, run the plain command above — it should work normally. (Note: the old slf4j-api 1.7.21 conflict is gone with the removed dependency chain; the resolver now brings slf4j-api 2.0.11.)
- Reminders are email only: no browser notification channel remains in the code, so there is nothing to test for notifications.

- **Live API smoke test passed** (H2, app run from the compiled classes on port 8080): register Alice + Bob, Alice creates a task, Bob gets **404** on it and an empty day list, Alice gets it back, tracker example returns the 14-day items, rollover returns 0 when there is nothing to carry.
- **Frontend build passed**: `npm run build` in `frontend/` (Vite 5.4, 32 modules).
- **Not verified here**: plain `mvn test` / `mvn package` on a normal machine (needs Yash to run it), Docker build (no Docker here), Render/Vercel deploy (no accounts connected here), real email delivery to an inbox (needs SMTP env vars — dispatch is logged, not observed in an inbox here), MySQL profile against a real MySQL (H2 was used here; the MySQL profile follows the Banking project's proven pattern).
