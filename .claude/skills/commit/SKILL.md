---
name: commit
description: Make clean commits in both ClassLink repositories, following the project rules.
disable-model-invocation: true
---

1. Run `git status` and `git diff` in `../classlink` and `../class-link-frontend`.
2. Stop if either repository is on `main` or `development`.
3. Stop if a change contains a password, key or token. Leave out `.env`, and leave out changes to `application.properties` and `application-test.properties` unless the user asks for them.
4. Group the changes into small commits that each hold one logical change, with messages such as `feat: add class timetable`. Show the plan and wait for approval.
5. Commit. Do not push unless the user asks.
