---
name: build-feature
description: Build one ClassLink feature from the database to the screen, following the spec and project rules. Use when asked to build, add or continue a feature such as classes, enrolment, fees, attendance or exams.
argument-hint: "[feature, or empty for the next one]"
---

Build this feature: $ARGUMENTS

If no feature is named, take the first unfinished step under "Build order" in `../docs/brief-checklist.md`.

## 1. Plan

1. Read the matching section of `../docs/spec.md`, then `../docs/architecture.md`. Section 13.2 of `architecture.md` wins where they differ.
2. Read an existing feature as the pattern: the `student` module in the backend, and `src/pages/office/Students.jsx` with its dialog, hook, API file and schema in the frontend.
3. List the requirement IDs you will build and the ones you will leave out. Show this list and wait for approval before writing code.
4. Follow the branch rule in `CLAUDE.md`. If the work this feature needs is not yet in `development`, say so and ask which branch to start from.

## 2. Backend (`../classlink`)

1. Add a new Flyway migration with the next version number. Never edit a migration that has already run.
2. Give each institute table `institute_id`, `UNIQUE (institute_id, id)` and composite foreign keys.
3. Write the entity, repository, DTOs, service interface and implementation, then the controller with `@PreAuthorize`.
4. Audit the changes listed in `spec.md` section 4.12, in the same transaction.
5. Write tests for the rules, the roles, and separation between two institutes.
6. Run `mvnw.cmd test`. It needs MySQL and the `TEST_DB_*` variables. If they are missing, say so instead of skipping the tests silently.

## 3. Frontend (`../class-link-frontend`)

1. Write the API file, hook, Yup schema and page, then the route and menu item for each role allowed in `spec.md` section 3.2.
2. Add every text in both English and Sinhala, including new backend error codes. Ask the user to check the Sinhala.
3. Include loading, empty, error and success states, and check the page at 360 px wide.
4. Run `npm run lint`, `npm test` and `npm run build`.

## 4. Finish

1. Use the `tenant-reviewer` agent on the backend changes and fix what it finds.
2. Update `../docs/brief-checklist.md` and the "Current state" line in both `CLAUDE.md` files.
3. Report what works, what was left out, and which tests ran and their result. Do not commit unless asked.
