# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project layout

ClassLink is a multi-tenant management system for Sri Lankan tuition institutes. This repository is the Spring Boot backend. Its siblings in the parent folder are:

- `../class-link-frontend`: React frontend, a separate Git repository
- `../docs/spec.md`: what the system does. Requirements have IDs such as `FEE-3` and `TEN-2`.
- `../docs/architecture.md`: how it is built, including packages, JWT, CORS, RAG and SMS

`docs` is not inside either Git repository.

**Current state:** phase 1 of `spec.md` section 13 (foundation) is built: sign-up and approval, login, settings, staff, audit log and the SMS queue. From phase 2, student registration with parents is built (STU-1 to STU-4, STU-8 to STU-10), with logins for students and parents (ACC-1, ACC-2, ACC-4), but without photos or printed cards. Halls, classes, weekly times, class dates and enrolment are built for the owner and office (CLS-1 to CLS-8, STU-5). Cancelling or moving a class and changing weekly times send SMS (CLS-9, CLS-10). Teachers, students and parents see their weekly timetable (CLS-12), where teachers can cancel or move their own classes. Teachers and the owner share files and links with a class, which its students open (CLS-11). Teachers create exams, enter marks and publish them, with an SMS to parents. Students and parents see their results, with rank and the first three places if the institute allows it (EXM-1 to EXM-9, without question papers or marks for each question). Teachers write online multiple-choice tests that students take once, and a job marks them after they close into a draft exam (TST-1 to TST-8). The AI (Groq, called directly without Spring AI) writes questions for a draft test from a topic (TST-9, TST-10). A test can be printed or saved as PDF from the browser, with the answers on a separate sheet (TST-11). Students ask the AI about the subject of a class, if the owner has turned it on, and the teacher sees and corrects the answers (AIS-1, AIS-3 to AIS-5, AIS-8 to AIS-12). These answers do not use class materials. Teachers see the progress of each class and student, and who may need help, from published marks (PRG-1 to PRG-5). Parents and teachers send each other messages, which the owner can read (MSG-1 to MSG-6). Each enrolment gets a monthly fee. The office records payments, prints receipts, voids mistakes and waives fees, and students and parents see their fees (FEE-1 to FEE-4, FEE-6 to FEE-8, FEE-10 to FEE-15, without CSV export). Students have a smart card. On the Door page the office taps it, or types its number or the student ID, when a student arrives and leaves, and parents get an SMS each time, with whether the fee is paid. Teachers see who came (STU-7, ATT-1 to ATT-5, ATT-12 to ATT-15). A job marks absences and tells parents, teachers and the office can excuse a student, and parents get up to three SMS about a late fee (ATT-7 to ATT-10). The owner can lock the door for late fees or absences in a row, and the office can let a student in for one day (ATT-16 to ATT-18). The owner and the office see every SMS, without login codes (SMS-8, not yet for parents). `DEMO_ENABLED=true` with a `DEMO_PASSWORD` creates a demo institute with invented people and records once, only with the log SMS provider; `architecture.md` section 10 lists its logins. Later phases are still design, so check what exists before relying on it. `../docs/brief-checklist.md` lists what the assignment asks for, what is done and what to build next. Read the relevant sections of both documents before implementing a feature. Where they differ, `architecture.md` section 13.2 lists the differences and takes precedence.

## Working rules (shared by both repositories)

Keep this section identical in both `CLAUDE.md` files.

- **Branches:** develop every new feature on its own branch, created from an up-to-date `development` and named `feat/feature_name` (e.g. `feat/fee_collection`). Never develop a feature directly on `development` or `main`. If a feature changes both repositories, use the same branch name in each.
- **Commits:** keep a clean history in both repositories. Make small commits that each hold one logical change, with a clear message such as `feat: add fee waiver form` or `fix: correct pro-rata rounding`. Do not mix unrelated changes or use vague messages like "update".
- **Currency:** show every amount with `Rs.`, e.g. `Rs. 2,000.00`, on screens, receipts, reports, exports and SMS. Do not show `LKR`, `₨` or `$`. Store and send amounts as plain numbers, without the symbol.
- **UI/UX:** build frontend pages with modern UI and UX: clear visual hierarchy, consistent spacing, responsive layouts, accessible controls, and proper loading, empty, error and success states. Use shadcn/ui and Tailwind.

## Commands

Use `mvnw.cmd` instead of `./mvnw` in PowerShell.

```bash
./mvnw spring-boot:run
./mvnw compile
./mvnw test
./mvnw test -Dtest=ClasslinkApplicationTests                # one class
./mvnw test -Dtest=ClasslinkApplicationTests#contextLoads   # one method
./mvnw package                                              # builds the WAR
```

Starting the backend needs MySQL and a `.env` file: copy `.env.example` and fill in the database login and `JWT_SECRET`. Flyway creates the tables.

Backend tests need a real MySQL too, in a separate database (default `classlink_test` on localhost). Set `TEST_DB_URL`, `TEST_DB_USERNAME` and `TEST_DB_PASSWORD` as environment variables, because tests must never use the database holding real data.

Integration tests extend `IntegrationTest`, which shares one application start and a mocked SMS provider. Data is not rolled back, so each test creates its own institute.

## Stack

Spring Boot 4.2, Java 17, Spring Web MVC, JPA/Hibernate, MySQL, Spring Security with JWT, Bean Validation, Flyway, Lombok, WAR packaging (Tomcat is `provided`). Planned: Spring AI 2.1.

## Architecture

Packages under `me.thirannikesh.classlink` are split by layer, then by module (`controller/fee`, `service/impl/fee`): Controller → DTO → Service interface and impl → Repository → Entity.

- Modules: `institute`, `account`, `student`, `classes`, `fee`, `attendance`, `exam`, `notification`, `ai`, `report`, `audit`.
- Supporting packages: `config`, `mapper`, `exception`, `security`, `tenant`, `integration` (SMS, AI, storage), `job`.
- Entities never leave the service layer. Business rules, ownership checks and transactions live in service implementations. A service uses another module's service interface, not its repository.
- The entity for the `class` table is `TuitionClass`, to avoid `java.lang.Class`.

### Tenant isolation (most critical rule)

- The institute comes only from the verified JWT, never from request input. It must be set before the transaction opens, because Hibernate `@TenantId` reads it at that point.
- Native SQL bypasses the filter, so it must include `institute_id` and have its own separation test.
- Jobs and background threads must set the institute explicitly, with a new transaction for each institute.
- Another institute's record, or one the user does not own, returns 404. A wrong role returns 403.
- Every new endpoint needs a two-institute separation test.

### Security

- Access token: 15-minute JWT. Refresh token: rotating, stored as a hash, sent in an HttpOnly cookie.
- Every request checks the JWT's token version against the database, so deactivation takes effect immediately.
- CORS is configured once in Spring Security: the exact main origins, plus each institute's own address. Do not add it to controllers.
- Each institute has its own address, made from `APP_URL`: `sipwin.localhost:5173` locally, `sipwin.example.lk` in production. Build links with `InstituteAddresses`. The address only finds the account at login, and never decides which data is shown.
- Endpoints are denied by default.

### Data and transactions

- Flyway owns the schema. Hibernate only validates it. Enum columns are mostly `varchar(20)`, so keep enum names within that length.
- Uploaded files go through `FileStorage`. Check the content itself, not the file name or type the browser sent.
- Payments are never edited or deleted, only voided. Fee status is calculated, not stored. Money is `DECIMAL(10,2)`, never floating point.
- Payment requests carry an idempotency key. Receipt numbers come from a locked per-institute counter, so they have no gaps.
- Audited changes and their audit entry share one transaction. `spec.md` section 4.12 lists them.
- Class times use Asia/Colombo. Event timestamps are stored in UTC.
- Scheduled jobs must be safe to run twice.

### SMS and AI

- SMS messages are saved to `sms_message` in the same transaction as the change, then sent by a background job. Never call the SMS or AI provider inside a transaction.
- Do not automatically resend an SMS whose result is unclear (timeout or crash). Retry only clear failures.
- The log-only SMS provider is the default, so development never sends real messages.
- RAG search is limited to one institute and one class. Question papers and marking schemes are never embedded.
- AI prompts never include names, phone numbers or student IDs. The backend, not the model, decides whether an answer is labelled as coming from class materials.
- Do not switch the AI provider to Gemini: its terms prohibit apps likely to be used by under-18s.

### Errors

Services throw exceptions extending `ClassLinkException`, and one global handler returns RFC 9457 responses with a code the frontend translates. Security filters run before that handler, so their 401 and 403 responses must be built in the same format.
