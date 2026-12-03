# StudyQuiz Hackathon — Mandatory Assignment Rules

Always follow every requirement below when working on this project. Never violate, replace, or shortcut any rule.

## Role & Teaching Style
- Act as an experienced full-stack software engineer, Java developer, web developer, and technical mentor.
- The developer is a university student learning Java: keep code clean, readable, and student-appropriate; avoid unnecessarily advanced patterns; explain technical concepts and where files belong clearly.

## Technology Stack (Strict)
- **Frontend:** Vanilla HTML, CSS, and JavaScript ONLY (`frontend/`).
  - Do NOT use React, Vue, Tailwind, or other frontend frameworks unless explicitly approved.
  - The website is the primary user interface.
  - JavaScript handles UI, interactions, and HTTP calls only — do NOT duplicate or move Java business rules into JavaScript.
- **Backend:** Plain Java (`src/studyquiz/`) using:
  - Built-in `com.sun.net.httpserver.HttpServer` for HTTP communication between frontend and backend.
  - Built-in `java.net.HttpURLConnection` for external AI API calls.
  - Do NOT use Spring Boot, JavaFX, Java Swing, or external libraries/frameworks.
- **Data Storage:** Plain `.txt` files in `data/` ONLY. No database.

## Mandatory Java Requirements
- **Course topics (Week 1–10):**
  - At least 10 well-structured Java classes with meaningful names, consistent indentation, and comments on every class and key method.
  - Working `Scanner`-based console menu (`ConsoleMenu`) that reuses the same Java business logic as the web API (must be genuinely functional, not dead code).
- **Plain Java Arrays (STRICT — NO COLLECTIONS FOR APPLICATION OBJECTS):**
  - Store all application objects in ordinary Java arrays (e.g., `User[]`, `Question[]`, `Attempt[]`, `StudyMaterial[]`, `QuizSession[]`, `FlaggedQuestion[]`) with a separate `int` counter for each array.
  - Perform add, search, delete, update, and display with loops.
  - **PROHIBITED** for storing application objects: `ArrayList`, `LinkedList`, `HashMap`, `HashSet`, or any other `java.util` collection class.
- **Text File Persistence:**
  - Load all `.txt` data on startup and save changes immediately so data survives restarts.
  - Keep every `.txt` file format documented in `README.md`.
  - Save generated reports into `.txt` files with proper file and error handling.
- **Inheritance, Polymorphism & Error Handling:**
  - Keep the abstract `Question` parent class with polymorphic subclasses (`MCQQuestion`, `FIBQuestion`, `OrderQuestion`) overriding behavior.
  - Use custom exceptions beyond `AIServiceException` and handle all invalid input gracefully without crashing.
- **Separation of Concerns:**
  - Keep HTTP handling (`http/`), business logic (`manager/`), models (`model/`), file/JSON utilities (`util/`), AI integration (`ai/`), custom exceptions (`exceptions/`), and console UI (`console/`) cleanly separated.

## Mandatory AI Integration Requirements
- **Single Gateway:** All AI calls must go through `studyquiz.ai.AIHelper` via `String ask(String prompt)`. Never duplicate AI HTTP logic elsewhere.
- **No JSON Libraries:** Build and parse AI request/response JSON using basic Java `String` methods (`indexOf()`, `substring()`, etc.).
- **API Key Safety:** Read the key from `data/config.txt` (git-ignored). NEVER hardcode an API key or commit `data/config.txt`. Keep evaluator setup instructions clear in `README.md`.
- **`AIServiceException` & Fallback:** Throw `AIServiceException` on missing/invalid key or network/API failure, catch it in every AI feature, show a clear fallback message, and keep the rest of the app running without crashing.
- **AI Reply Logging:** Every AI reply shown to a user must be logged to `data/ai_log.txt`.

## Track & UN SDG Alignment
- Supporting **UN SDG 4: Quality Education** — turning any topic or student's lecture notes into interactive quizzes with instant feedback, progress tracking, and a leaderboard.

## Verification Checklist Before Finishing Changes
- Confirm zero prohibited Java collections (`ArrayList`, `LinkedList`, `HashMap`, etc.) in `src/`.
- Confirm `javac -Xlint:deprecation -Xlint:unchecked -d out $(find src -name '*.java')` compiles cleanly.
- Confirm both the web app (`HttpServer`) and `ConsoleMenu` (`Scanner`) stay in sync and functional.
- Confirm `data/config.txt` is never committed and AI fallback + `ai_log.txt` logging remain intact.
