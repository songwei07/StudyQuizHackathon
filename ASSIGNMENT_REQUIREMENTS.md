# Hackathon Assignment — Binding Rules (READ BEFORE ANY CODE CHANGE)

This file is the permanent record of the assignment requirements. Every feature,
refactor and bug fix in this project must comply with it.

## Project identity
- App: **StudyQuiz** — quiz-based learning web app (guest-first, quiz player,
  progress tracking, leaderboard, study-material upload, AI features).
- Implied SDG: **UN SDG 4 — Quality Education** (already shown in the site footer).
- Track: TBD — waiting for the assignment document (page 4, eight tracks).

## Technology stack (mandatory)
- Frontend: HTML + CSS + vanilla JavaScript. No frontend frameworks.
- Backend: Java only, using `com.sun.net.httpserver.HttpServer` and
  `java.net.HttpURLConnection`. No Spring Boot, no JavaFX, no Swing, no extra
  backend frameworks. Java owns ALL business rules; JavaScript only handles
  interaction, presentation and talking to the backend.
- Storage: plain `.txt` files only. No database, no JSON libraries.

## Mandatory Java requirements
1. **At least 10 Java classes**, meaningful names, good OOP, comments on every
   class and key method.
2. **Plain Java arrays only** for storing objects (`Question[]`, `User[]`, …),
   each with a separate `int` counter. Loops for add/search/delete/update/display.
   **PROHIBITED: ArrayList, LinkedList, HashMap, any java.util collection for
   app objects.**
3. **Text file persistence**: load on start, save on change, document every
   file's format, save generated reports to files, robust file error handling.
4. **Working Scanner console menu** in Java (a real second interface, reusing
   the same business logic as the web interface).
5. **AIHelper** — the ONLY class that talks to the AI API:
   `String ask(String prompt)` via `HttpURLConnection`; JSON built and parsed
   with basic String methods (`indexOf`, `substring`); no external libraries.
6. **API key from `config.txt`** — never hardcoded, never committed to GitHub;
   evaluator instructions provided.
7. **AIServiceException** — custom exception thrown on missing/invalid key or
   connection failure; features catch it, show a fallback message, app keeps
   running. App must NEVER crash because AI is unavailable.
8. **AI replies are logged** to `ai_log.txt` whenever shown to a user.
9. **Inheritance & polymorphism** (rubric-assessed): at least one abstract
   parent class, at least two subclasses overriding methods, plus extra custom
   exceptions where useful; invalid input never crashes the app.

## Architecture separation
Keep separate: HTTP handlers / business logic (manager-service classes) /
model classes / file handling / AIHelper+AIServiceException / console menu.
Frontend and data (txt files, config.txt, ai_log.txt, reports) in separate
folders. Backend and frontend communicate over HTTP with JSON.

## Workflow stages (do not skip ahead)
1. Assignment analysis (tracks + SDG)  2. Ideation  3. System planning
4. Frontend  5. Java backend  6. Integration  7. Testing & submission.

## Current status
- Stage 4 (frontend) is essentially done: `frontend/` — vanilla HTML/CSS/JS,
  full page set, `api.js` documents the whole backend endpoint contract,
  `mock.js` provides demo data until the Java backend exists.
- `src/main.java` is a placeholder hello-world.
- **Next: Stage 5 — the Java backend**, implemented to the contract in
  `frontend/js/api.js` comments, obeying every rule above.
- At integration time `mock.js` gets deleted (or stays dev-only via ?mock=1).
