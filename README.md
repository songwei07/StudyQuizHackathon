# StudyMate — Personal AI Study Companion

An AI-powered personal study companion for the university hackathon.
**Supporting UN SDG 4: Quality Education** — StudyMate reads your lecture notes,
coaches you with a hint-first AI Tutor, generates interactive quizzes with instant
Java grading, records every wrong answer in an AI Mistake Notebook, diagnoses
weaknesses in a Knowledge Gap Tracker, and builds a personalized daily exam
revision plan.

## Tech stack

- **Frontend:** HTML + CSS + vanilla JavaScript (no frameworks), in `frontend/`
- **Backend:** Java 17+ with the built-in `com.sun.net.httpserver.HttpServer`
- **Storage:** plain `.txt` files in `data/` (no database)
- **AI:** OpenAI-compatible chat API via `java.net.HttpURLConnection`,
  JSON built and parsed with basic String methods (no libraries)

## How to run

From the project root:

```bash
javac -d out $(find src -name '*.java')
java -cp out studyquiz.Main
```

Then open **http://localhost:8765** in a browser.
The same command also opens a text console menu (Scanner) that reuses the
exact same business logic — both interfaces run at the same time.

> Demo-only mode (no backend): open `frontend/index.html?mock=1`.

## Configuring the AI key (evaluator instructions)

The AI is the ILMU API (the assignment recommends ILMUcode, sponsored
credits). A free key comes with an ILMU Console account:

1. Sign up at https://console.ilmu.ai (new accounts get starter credit).
2. Dashboard -> Keys -> Create New Key, copy the `sk-...` key.
3. Create the file `data/config.txt` (it is git-ignored) and put ONE
   line in it: the key.
4. Restart the application.

The Google Gemini free tier is kept as an automatic fallback provider,
so a Gemini key (`AIza...`) also works in the same file.

Without a key the app still works fully with the saved question bank;
AI features (topic quiz generation, material quizzes, wrong-answer
explanations, video suggestions) show a friendly fallback message
instead - the app never crashes because AI is down.

## Project structure

```
frontend/            website (HTML/CSS/JS) - presentation only
src/studyquiz/
  Main.java          entry point: starts server + console menu
  http/              QuizServer (HttpServer), ApiRouter (JSON replies)
  console/           ConsoleMenu (Scanner-based text menu)
  manager/           business logic: users, question bank, quiz scoring,
                     progress/leaderboard, materials
  model/             Question (abstract) + MCQ/FIB/Order subclasses,
                     User, QuizSession, Attempt, StudyMaterial
  ai/                AIHelper (only class calling the AI API),
                     AIServiceException
  util/              Json (String-method JSON), FileStore (.txt handling)
data/                all .txt data files (created on first run)
```

## Data file formats (all in `data/`)

| File | Format (one record per line, `|`-separated) |
|---|---|
| `users.txt` | `userId\|role\|displayName\|username\|password` |
| `questions.txt` | `MCQ\|id\|topic\|difficulty\|text\|explanation\|opt1;opt2;...;opt4\|answerLetter`<br>`FIB\|id\|topic\|difficulty\|text\|explanation\|accepted1;accepted2`<br>`ORDER\|id\|topic\|difficulty\|text\|explanation\|item1;item2;...` |
| `attempts.txt` | `timestamp\|userId\|topic\|difficulty\|mode\|correct\|total\|secondsTaken\|pointsEarned` |
| `materials.txt` | `materialId\|userId\|fileName\|kind\|characters\|uploadedAt\|textFile` |
| `material_<id>.txt` | the full extracted text of one uploaded file |
| `config.txt` | the AI API key (one line; never commit it) |
| `ai_log.txt` | `timestamp\|prompt excerpt\|AI answer` — every AI reply shown to a user is logged here |
| `flags.txt` | `flagId\|userId\|questionId\|topic\|difficulty\|questionText\|correctAnswer\|flaggedAt` |
| `mistakes.txt` | `mistakeId\|userId\|topic\|difficulty\|questionText\|studentAnswer\|correctAnswer\|explanation\|status\|recordedAt` |
| `exams.txt` | `examId\|userId\|subject\|examDate\|dailyMinutes\|topicsCsv\|createdAt` |
| `revision_tasks.txt` | `taskId\|userId\|examId\|topic\|minutes\|priority\|reason\|done\|plannedDate` |
| `progress_report_<userId>.txt` | generated progress report |

## Assignment requirement map

- **10+ Java classes** — 16 classes across model/manager/http/console/ai/util.
- **Plain arrays + counters** — every manager stores its objects in
  `Type[] array` with a separate `int count`; add/search/delete/update/display
  are all loops. No ArrayList/HashMap for application objects.
- **Text file persistence** — loaded on start, saved on change; formats above.
- **Working Scanner console menu** — `ConsoleMenu` (option loop, quiz play,
  register/login, leaderboard, material upload).
- **AIHelper + config.txt key** — single AI gateway, `String ask(String prompt)`,
  hand-built/parsed JSON, key never hardcoded; `data/config.txt` is git-ignored.
- **AIServiceException** — thrown on missing key/connection failure, caught
  everywhere AI is used, friendly fallback shown, app keeps running.
- **AI replies logged** — `data/ai_log.txt` on every successful ask.
- **Inheritance & polymorphism** — abstract `Question` with `MCQQuestion`,
  `FIBQuestion`, `OrderQuestion` overriding `isCorrect`, `correctAnswerText`, etc.
- **HTTP communication** — `QuizServer` serves the frontend and the `/api/*`
  JSON endpoints; the browser never sees a correct answer before checking.
- **Separation of concerns** — HTTP handling (http/), business logic
  (manager/), models (model/), file handling (util/), AI (ai/), console UI
  (console/).

## Notes

- Scoring lives entirely in Java (points: EASY 10 / MEDIUM 15 / HARD 20,
  +5 member finish bonus; only members earn leaderboard points).
- The upload endpoint accepts PDF / PPTX / TXT up to 5 MB; PPTX text is
  read from slide XML `<a:t>` tags, PDF text from inflated content streams.
  Scanned PDFs are rejected with a clear message.
