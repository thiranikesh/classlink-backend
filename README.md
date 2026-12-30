# ClassLink: backend

ClassLink helps Sri Lankan tuition institutes run their classes, fees, attendance and results in one place. Many institutes use the same system, each with its own web address, staff, teachers, students and parents, and none can see another's data.

This repository is the API, built with Spring Boot and MySQL. The website is in [classlink-frontend](https://github.com/thiranikesh/classlink-frontend).

**Live demo:** https://demo.classlink.thirannikesh.me/login (see [Demo institute](#demo-institute))

## What it does

| Area | Features |
|---|---|
| Institutes | Sign-up, approval by a platform admin, settings, logo, staff accounts, log of important changes |
| Students | Registration with parents, smart cards, enrolment, logins for students and parents |
| Classes | Halls, weekly timetable, cancelled and moved classes, shared files and links |
| Attendance | Arriving and leaving by card or student ID, absences, optional door lock for late fees or absences in a row |
| Fees | Monthly fees, payments, receipts, voided payments, waived fees, reminders |
| Exams | Marks, published results, optional rank, progress of each class and student |
| Online tests | Multiple-choice tests marked by the system, with questions written by AI from a topic |
| AI questions | Students ask about the subject of a class, and the teacher can correct the answers |
| Messages | SMS queue in English and Sinhala, and chat between parents and teachers |

SMS are written to the log and not sent to phones, because no SMS company is connected yet.

Not built yet: reports for owners, AI answers from class materials, printed student cards, and export of fees.

## Technology

Java 17, Spring Boot 4.2, Spring Security with JWT, Spring Data JPA (Hibernate), MySQL 8, Flyway, Lombok and Maven. AI answers come from Groq.

## Run it on your computer

You need **Java 17** and **MySQL 8**. Maven is included.

1. Copy the example settings:

   ```bash
   cp .env.example .env
   ```

2. Fill in `.env`. Only these are needed to start:

   | Setting | Value |
   |---|---|
   | `DB_USERNAME`, `DB_PASSWORD` | A MySQL user that may create the `classlink` database |
   | `JWT_SECRET` | A random value of at least 32 characters |
   | `PLATFORM_ADMIN_EMAIL`, `PLATFORM_ADMIN_PASSWORD` | The first platform admin, created at the first start. Remove both afterwards. |

   `GROQ_API_KEY` turns on the AI. Never commit `.env`.

3. Start it:

   ```bash
   ./mvnw spring-boot:run        # Linux, macOS, Git Bash
   .\mvnw.cmd spring-boot:run    # PowerShell
   ```

The API runs at `http://localhost:8080/api/v1`, and Flyway creates the tables. Next, start the [frontend](https://github.com/thiranikesh/classlink-frontend).

If a login asks for a 6-digit code, look for it in this terminal.

### Demo institute

Add these to `.env` and restart:

```properties
DEMO_ENABLED=true
DEMO_PASSWORD=choose-10-to-72-characters
```

This creates one institute with invented people and about three months of records. Log in at `http://demo.localhost:5173/login`. Everyone uses the demo password:

| Role | Username |
|---|---|
| Owner | `owner@demo.example` |
| Office | `office@demo.example` |
| Teacher | `teacher@demo.example` |
| Student | `DEMO-00001`, `DEMO-00002`, `DEMO-00003` |
| Parent | `0700000001`, `0700000002` |

On the Door page, use card `CARD0001` for a student who has paid, and `CARD0002` for one with a late fee.

## Tests

The tests need a real MySQL, in a separate database that never holds real data:

```bash
export TEST_DB_URL="jdbc:mysql://localhost:3306/classlink_test?createDatabaseIfNotExist=true"
export TEST_DB_USERNAME=...
export TEST_DB_PASSWORD=...
./mvnw test
```

In PowerShell, set them with `$env:TEST_DB_URL = "..."`. The tests never call the real AI.

## How it is organised

```mermaid
flowchart LR
    R[Request] --> S[Security<br/>JWT check]
    S --> C[Controller]
    C --> V[Service<br/>rules and transactions]
    V --> P[Repository]
    P --> D[(MySQL)]
    V --> Q[SMS queue]
    J[Scheduled jobs] --> V
```

The code is in `src/main/java/me/thirannikesh/classlink`, split by layer and then by module, such as `controller/fee` and `service/impl/fee`.

| Package | Holds |
|---|---|
| `controller`, `dto` | The API and the data it receives and returns |
| `service` | Business rules and transactions |
| `repository`, `entity` | Database access |
| `security`, `tenant` | Login tokens, request limits and institute separation |
| `integration` | AI, SMS and file storage |
| `job` | Monthly fees, absences, reminders, class dates, marking tests, sending SMS |

Database changes are in `src/main/resources/db/migration`. Add a new file for each change, and never edit one that has already run.

## Rules that keep data safe

- **Institutes are kept separate.** The institute comes only from the checked login token, never from the request. Hibernate adds it to every query, and database keys include it as a second barrier. Another institute's record answers 404.
- **Logins can be stopped at once.** Each request checks the token against the database, so a deactivated account loses access immediately. Passwords are stored as BCrypt hashes, and the refresh token is in an HttpOnly cookie.
- **Payments are never edited or deleted.** A mistake is voided, and stays visible.
- **SMS are saved with the change that caused them,** in the same transaction, and sent afterwards by a job.
- **The AI never receives** names, phone numbers or student IDs from the system.

## Deployment

```bash
./mvnw package
```

This makes a WAR in `target/` that runs with `java -jar`. The nginx configuration, service file and server setup scripts are in the [`deploy` folder of the frontend repository](https://github.com/thiranikesh/classlink-frontend/tree/development/deploy).

In production, set `APP_URL` and `CORS_ALLOWED_ORIGINS` to the main `https` address, and `REFRESH_COOKIE_SECURE=true`.
