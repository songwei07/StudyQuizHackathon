package studyquiz.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.DuplicateUserException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.exceptions.LoginFailedException;
import studyquiz.exceptions.QuestionNotFoundException;
import studyquiz.exceptions.UnsupportedFileException;
import studyquiz.manager.FlagManager;
import studyquiz.manager.MaterialManager;
import studyquiz.manager.MistakeManager;
import studyquiz.manager.ProgressManager;
import studyquiz.manager.QuestionBank;
import studyquiz.manager.QuizManager;
import studyquiz.manager.RevisionPlannerManager;
import studyquiz.manager.TutorManager;
import studyquiz.manager.UserManager;
import studyquiz.model.Attempt;
import studyquiz.model.ExamGoal;
import studyquiz.model.FlaggedQuestion;
import studyquiz.model.MCQQuestion;
import studyquiz.model.Mistake;
import studyquiz.model.Question;
import studyquiz.model.QuizSession;
import studyquiz.model.RevisionTask;
import studyquiz.model.StudyMaterial;
import studyquiz.model.User;
import studyquiz.util.FileStore;
import studyquiz.util.Json;

/**
 * ApiRouter.java
 * Turns one HTTP request into a JSON response by calling the manager
 * classes. This class only translates: it reads the request, asks the
 * business logic (managers) for the answer and formats it as JSON.
 * No business rules live here - that is the managers' job.
 *
 * The endpoints match the contract documented in frontend/js/api.js.
 */
public class ApiRouter {

    private final UserManager users;
    private final QuestionBank bank;
    private final ProgressManager progress;
    private final MaterialManager materials;
    private final QuizManager quizzes;
    private final FlagManager flags;
    private final MistakeManager mistakes;
    private final RevisionPlannerManager planner;
    private final TutorManager tutor;

    public ApiRouter(UserManager users, QuestionBank bank, ProgressManager progress,
                     MaterialManager materials, QuizManager quizzes, FlagManager flags) {
        this(users, bank, progress, materials, quizzes, flags,
                new MistakeManager(), new RevisionPlannerManager(), null);
    }

    public ApiRouter(UserManager users, QuestionBank bank, ProgressManager progress,
                     MaterialManager materials, QuizManager quizzes, FlagManager flags,
                     MistakeManager mistakes, RevisionPlannerManager planner, TutorManager tutor) {
        this.users = users;
        this.bank = bank;
        this.progress = progress;
        this.materials = materials;
        this.quizzes = quizzes;
        this.flags = flags;
        this.mistakes = mistakes;
        this.planner = planner;
        this.tutor = tutor != null ? tutor : new TutorManager(quizzes.ai(), materials, progress, mistakes);
    }

    /**
     * Handle one /api/... request. Returns the response JSON, or throws
     * ApiException with status + message when something is wrong.
     * rawBody holds the request bytes (read once by the server); body is
     * the same bytes as UTF-8 text for the JSON endpoints.
     */
    public String handle(HttpExchange exchange, String method, String path,
                         String body, byte[] rawBody, Headers headers) throws ApiException {
        String key = method + " " + path;

        switch (key) {
            case "POST /api/guest/start":
                return guestStart();
            case "POST /api/auth/register":
                return register(body);
            case "POST /api/auth/login":
                return login(body, headers);
            case "GET /api/dashboard":
                return dashboard(effectiveUserId(currentUser(headers), headers));
            case "POST /api/quiz/start":
                return quizStart(currentUser(headers), body);
            case "POST /api/quiz/answer":
                return quizAnswer(currentUser(headers), body);
            case "POST /api/quiz/flag":
                return quizFlag(currentUser(headers), body);
            case "POST /api/quiz/finish":
                return quizFinish(currentUser(headers), body);
            case "GET /api/flags":
                return flagsJson(currentUser(headers));
            case "POST /api/flags/remove":
                return flagRemove(currentUser(headers), body);
            case "GET /api/progress":
                return progressJson(effectiveUserId(currentUser(headers), headers));
            case "GET /api/leaderboard":
                return leaderboardJson(currentUser(headers),
                        periodOfQuery(exchange));
            case "POST /api/materials/upload":
                return materialsUpload(exchange, rawBody, headers);
            case "GET /api/materials":
                return materialsList(effectiveUserId(currentUser(headers), headers));
            case "POST /api/materials/videos":
                return materialsVideos(currentUser(headers), body);
            case "POST /api/videos/topic":
                return topicVideos(body);
            case "GET /api/report/progress":
                return reportProgress(currentUser(headers));
            case "POST /api/tutor/ask":
                return tutorAsk(effectiveUserId(currentUser(headers), headers), body);
            case "GET /api/mistakes":
                return mistakesJson(effectiveUserId(currentUser(headers), headers), exchange);
            case "POST /api/mistakes/status":
                return mistakeStatus(effectiveUserId(currentUser(headers), headers), body);
            case "POST /api/mistakes/delete":
                return mistakeDelete(effectiveUserId(currentUser(headers), headers), body);
            case "GET /api/planner":
                return plannerJson(effectiveUserId(currentUser(headers), headers));
            case "POST /api/planner/exam":
                return plannerCreateExam(effectiveUserId(currentUser(headers), headers), body);
            case "POST /api/planner/regenerate":
                return plannerRegenerate(effectiveUserId(currentUser(headers), headers), body);
            case "POST /api/planner/task":
                return plannerToggleTask(effectiveUserId(currentUser(headers), headers), body);
            case "POST /api/planner/exam/delete":
                return plannerDeleteExam(effectiveUserId(currentUser(headers), headers), body);
            case "POST /api/planner/advice":
                return plannerAdvice(effectiveUserId(currentUser(headers), headers), body);
            default:
                throw new ApiException(404, "Unknown endpoint: " + key);
        }
    }

    /* ---------- helpers ---------- */

    /** First value of a header, or null when the header is absent. */
    private static String header(Headers headers, String name) {
        if (headers == null) {
            return null;
        }
        java.util.List<String> values = headers.get(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    /** The user identified by the X-User-Id header (null when unknown). */
    private User currentUser(Headers headers) {
        String id = header(headers, "X-User-Id");
        return id == null ? null : users.findById(id);
    }

    /**
     * Consistent user id used across GET and POST endpoints even if the browser
     * sends an older guest id after a server restart (prevents "anon" vs "" mismatches).
     */
    private String effectiveUserId(User user, Headers headers) {
        if (user != null) {
            return user.getUserId();
        }
        String raw = header(headers, "X-User-Id");
        if (raw != null && raw.matches("[A-Za-z0-9_-]{1,32}")) {
            return raw;
        }
        return "anon";
    }

    private String ok(String json) {
        return json;
    }

    /* ---------- auth ---------- */

    private String guestStart() {
        User guest = users.createGuest();
        return "{\"userId\":\"" + guest.getUserId() + "\",\"role\":\"GUEST\","
                + "\"displayName\":\"Guest\"}";
    }

    private String register(String body) throws ApiException {
        String displayName = Json.textOf(body, "displayName");
        String username = Json.textOf(body, "username");
        String password = Json.textOf(body, "password");
        String guestId = Json.textOf(body, "guestId");

        try {
            if (displayName.isEmpty()) {
                throw new InvalidInputException("Please enter a display name.");
            }
            if (username.isEmpty() || !username.matches("[A-Za-z0-9]{3,20}")) {
                throw new InvalidInputException("Username must be 3-20 letters or digits.");
            }
            if (password.length() < 6) {
                throw new InvalidInputException("Password must be at least 6 characters.");
            }
            User member = users.register(displayName, username, password, guestId);
            if (guestId != null && !guestId.isEmpty()) {
                progress.reassignAttempts(guestId, member.getUserId());
                mistakes.reassignMistakes(guestId, member.getUserId());
                planner.reassign(guestId, member.getUserId());
            }
            return "{\"userId\":\"" + member.getUserId() + "\",\"role\":\"MEMBER\","
                    + "\"displayName\":\"" + Json.escape(member.getDisplayName()) + "\"}";
        } catch (DuplicateUserException error) {
            throw new ApiException(400, error.getMessage(), "DUPLICATE_USER");
        } catch (InvalidInputException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        }
    }

    private String login(String body, Headers headers) throws ApiException {
        String username = Json.textOf(body, "username");
        String password = Json.textOf(body, "password");
        String guestId = Json.textOf(body, "guestId");

        if (username.isEmpty() || password.isEmpty()) {
            throw new ApiException(400, "Please enter your username and password.", "INVALID_INPUT");
        }
        try {
            User member = users.login(username, password);
            if (guestId != null && !guestId.isEmpty()) {
                progress.reassignAttempts(guestId, member.getUserId());
                mistakes.reassignMistakes(guestId, member.getUserId());
                planner.reassign(guestId, member.getUserId());
            }
            return "{\"userId\":\"" + member.getUserId() + "\",\"role\":\"MEMBER\","
                    + "\"displayName\":\"" + Json.escape(member.getDisplayName()) + "\"}";
        } catch (LoginFailedException error) {
            throw new ApiException(400, error.getMessage(), "LOGIN_FAILED");
        }
    }

    /* ---------- dashboard & topics ---------- */

    private String dashboard(String id) {

        // Learning streak (LeetCode-style, computed in Java).
        int streak = progress.streakOf(id);

        // Learning history (up to 10, newest first) - the overview page
        // now shows the history instead of statistics cards.
        Attempt[] history = progress.attemptsOf(id);
        StringBuilder historyJson = new StringBuilder();
        int historyCount = Math.min(10, history.length);
        for (int i = 0; i < historyCount; i++) {
            Attempt a = history[i];
            if (historyJson.length() > 0) {
                historyJson.append(',');
            }
            historyJson.append("{\"timestamp\":\"").append(a.getTimestamp())
                    .append("\",\"topic\":\"").append(Json.escape(a.getTopic()))
                    .append("\",\"difficulty\":\"").append(Json.escape(a.getDifficulty()))
                    .append("\",\"correct\":").append(a.getCorrect())
                    .append(",\"total\":").append(a.getTotal())
                    .append(",\"accuracy\":").append(a.accuracy())
                    .append(",\"pointsEarned\":").append(a.getPointsEarned()).append("}");
        }

        // Recommendations stay: the overview links each one to a quiz.
        String[][] weakest = topicAccuracy(id, 3, true);
        StringBuilder recommendations = new StringBuilder();
        for (int i = 0; i < weakest.length; i++) {
            if (recommendations.length() > 0) {
                recommendations.append(',');
            }
            String difficulty = Double.parseDouble(weakest[i][1]) < 60 ? "EASY" : "MEDIUM";
            recommendations.append("{\"topic\":\"").append(Json.escape(weakest[i][0]))
                    .append("\",\"difficulty\":\"").append(difficulty)
                    .append("\",\"reason\":\"Your accuracy here is ")
                    .append(Math.round(Double.parseDouble(weakest[i][1])))
                    .append("%. A little more practice will help.\"}");
        }
        String[] starters = { "Java Object-Oriented Programming",
                "Trigonometric Identities", "Cybersecurity Fundamentals" };
        for (int i = 0; i < starters.length && countEntries(recommendations.toString()) < 3; i++) {
            if (containsTopic(recommendations.toString(), starters[i])) {
                continue;
            }
            if (recommendations.length() > 0) {
                recommendations.append(',');
            }
            recommendations.append("{\"topic\":\"").append(Json.escape(starters[i]))
                    .append("\",\"difficulty\":\"MEDIUM\",")
                    .append("\"reason\":\"Popular with students this week.\"}");
        }

        // Upcoming exam summary + unresolved mistake count for Overview sidebar
        int unresolvedMistakes = mistakes.unresolvedCount(id);
        String upcomingExamJson = "null";
        ExamGoal[] userExams = planner.examsOf(id);
        if (userExams.length > 0) {
            ExamGoal next = userExams[0];
            RevisionTask[] examTasks = planner.tasksOf(id, next.getExamId());
            int doneCount = 0;
            for (int i = 0; i < examTasks.length; i++) {
                if (examTasks[i].isDone()) { doneCount++; }
            }
            upcomingExamJson = "{\"examId\":\"" + Json.escape(next.getExamId())
                    + "\",\"subject\":\"" + Json.escape(next.getSubject())
                    + "\",\"examDate\":\"" + Json.escape(next.getExamDate())
                    + "\",\"daysLeft\":" + RevisionPlannerManager.daysUntil(next.getExamDate())
                    + ",\"dailyMinutes\":" + next.getDailyMinutes()
                    + ",\"tasksDone\":" + doneCount
                    + ",\"tasksTotal\":" + examTasks.length + "}";
        }

        return "{\"streak\":" + streak
                + ",\"unresolvedMistakes\":" + unresolvedMistakes
                + ",\"upcomingExam\":" + upcomingExamJson
                + ",\"history\":[" + historyJson
                + "],\"recommendations\":[" + recommendations + "]}";
    }

    /** One daily-goal JSON object. */
    private String goal(String label, int current, int target) {
        int safeCurrent = Math.min(current, target);
        return "{\"label\":\"" + Json.escape(label) + "\",\"current\":" + safeCurrent
                + ",\"target\":" + target + ",\"done\":" + (safeCurrent >= target) + "}";
    }

    /** Count entries in a JSON array string. */
    private int countEntries(String jsonArray) {
        int count = 0;
        for (int i = 0; i < jsonArray.length(); i++) {
            if (jsonArray.charAt(i) == '{') {
                count++;
            }
        }
        return count;
    }

    /** True when the topic already appears in the recommendations text. */
    private boolean containsTopic(String json, String topic) {
        return json.indexOf(Json.escape(topic)) >= 0;
    }

    /**
     * Topics of one user with their accuracy, sorted.
     * weakest=true -> ascending (worst first); false -> descending.
     */
    private String[][] topicAccuracy(String userId, int limit, boolean weakest) {
        // collect distinct topics
        Attempt[] history = progress.attemptsOf(userId);
        String[] names = new String[history.length];
        int[] corrects = new int[history.length];
        int[] totals = new int[history.length];
        int distinct = 0;
        for (int i = 0; i < history.length; i++) {
            String topic = history[i].getTopic();
            int found = -1;
            for (int j = 0; j < distinct; j++) {
                if (names[j].equalsIgnoreCase(topic)) {
                    found = j;
                    break;
                }
            }
            if (found >= 0) {
                corrects[found] += history[i].getCorrect();
                totals[found] += history[i].getTotal();
            } else {
                names[distinct] = topic;
                corrects[distinct] = history[i].getCorrect();
                totals[distinct] = history[i].getTotal();
                distinct++;
            }
        }
        String[][] rows = new String[distinct][];
        for (int i = 0; i < distinct; i++) {
            double accuracy = totals[i] == 0 ? 0
                    : Math.round((corrects[i] * 1000.0) / totals[i]) / 10.0;
            rows[i] = new String[] { names[i], String.valueOf(accuracy) };
        }
        // selection sort
        for (int i = 0; i < distinct - 1; i++) {
            int pick = i;
            for (int j = i + 1; j < distinct; j++) {
                double a = Double.parseDouble(rows[j][1]);
                double b = Double.parseDouble(rows[pick][1]);
                if (weakest ? a < b : a > b) {
                    pick = j;
                }
            }
            if (pick != i) {
                String[] temp = rows[i];
                rows[i] = rows[pick];
                rows[pick] = temp;
            }
        }
        int size = Math.min(limit, distinct);
        String[][] result = new String[size][];
        for (int i = 0; i < size; i++) {
            result[i] = rows[i];
        }
        return result;
    }

    private String topics() {
        String[][] list = bank.topicList();
        StringBuilder json = new StringBuilder("{\"topics\":[");
        for (int i = 0; i < list[0].length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"name\":\"").append(Json.escape(list[0][i]))
                    .append("\",\"count\":").append(list[1][i]).append("}");
        }
        json.append("]}");
        return json.toString();
    }

    /* ---------- flags (review later) ---------- */

    /**
     * Flag one question of the running quiz for later review.
     * The correct answer is stored only WITH the flag; it is never sent
     * to the browser before the answer is checked.
     */
    private String quizFlag(User user, String body) throws ApiException {
        String sessionId = Json.textOf(body, "sessionId");
        String questionId = Json.textOf(body, "questionId");
        String userId = user == null ? "anon" : user.getUserId();
        try {
            boolean added = quizzes.flagQuestion(flags, userId, sessionId, questionId);
            if (!added) {
                throw new ApiException(400, "You already flagged this question.", "ALREADY_FLAGGED");
            }
            return "{\"flagged\":true,\"message\":\""
                    + Json.escape("Question flagged. Review it on your progress page.") + "\"}";
        } catch (QuestionNotFoundException error) {
            throw new ApiException(404, error.getMessage(), "QUESTION_NOT_FOUND");
        }
    }

    /** All flags of this user, newest first, for the review list. */
    private String flagsJson(User user) {
        String id = user == null ? "" : user.getUserId();
        FlaggedQuestion[] mine = flags.flagsOf(id);
        StringBuilder json = new StringBuilder("{\"flags\":[");
        for (int i = 0; i < mine.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"flagId\":\"").append(Json.escape(mine[i].getFlagId()))
                    .append("\",\"questionId\":\"").append(Json.escape(mine[i].getQuestionId()))
                    .append("\",\"topic\":\"").append(Json.escape(mine[i].getTopic()))
                    .append("\",\"difficulty\":\"").append(Json.escape(mine[i].getDifficulty()))
                    .append("\",\"questionText\":\"").append(Json.escape(mine[i].getQuestionText()))
                    .append("\",\"correctAnswer\":\"").append(Json.escape(mine[i].getCorrectAnswer()))
                    .append("\",\"flaggedAt\":\"").append(Json.escape(mine[i].getFlaggedAt()))
                    .append("\"}");
        }
        json.append("],\"count\":").append(mine.length).append("}");
        return json.toString();
    }

    /** Remove one reviewed flag. */
    private String flagRemove(User user, String body) throws ApiException {
        String flagId = Json.textOf(body, "flagId");
        String userId = user == null ? "" : user.getUserId();
        if (flags.remove(userId, flagId)) {
            return "{\"removed\":true}";
        }
        throw new ApiException(404, "That flagged question was not found.", "FLAG_NOT_FOUND");
    }

    /* ---------- quiz ---------- */

    private String quizStart(User user, String body) throws ApiException {
        String source = Json.textOf(body, "source");
        String topic = Json.textOf(body, "topic");
        String materialId = Json.textOf(body, "materialId");
        String difficulty = Json.textOf(body, "difficulty");
        int count = Json.intOf(body, "count", 10);
        boolean timed = Json.boolOf(body, "timed", false);

        try {
            QuizSession session = quizzes.startQuiz(user, source, topic, materialId,
                    difficulty, count, timed);
            return sessionJson(session);
        } catch (AIServiceException error) {
            throw new ApiException(503, error.getMessage(), "AI_UNAVAILABLE");
        } catch (InvalidInputException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        }
    }

    /** Build the session JSON WITHOUT any correct answers. */
    private String sessionJson(QuizSession session) {
        StringBuilder json = new StringBuilder();
        json.append("{\"sessionId\":\"").append(session.getSessionId())
                .append("\",\"topic\":\"").append(Json.escape(session.getTopic()))
                .append("\",\"difficulty\":\"").append(session.getDifficulty())
                .append("\",\"timed\":").append(session.isTimed())
                .append(",\"timeLimitSeconds\":").append(session.getTimeLimitSeconds())
                .append(",\"questions\":[");
        for (int i = 0; i < session.getQuestionCount(); i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append(questionJson(session.getQuestion(i)));
        }
        json.append("]}");
        return json.toString();
    }

    /** One question JSON (options included, answers never included). */
    private String questionJson(Question question) {
        StringBuilder json = new StringBuilder();
        json.append("{\"id\":\"").append(question.getId())
                .append("\",\"type\":\"").append(question.getType())
                .append("\",\"text\":\"").append(Json.escape(question.getText()))
                .append("\",\"instructions\":\"").append(Json.escape(question.getInstructions()))
                .append("\",\"difficulty\":\"").append(question.getDifficulty())
                .append("\",\"topic\":\"").append(Json.escape(question.getTopic()))
                .append("\",\"options\":[");
        if (question instanceof MCQQuestion) {
            MCQQuestion mcq = (MCQQuestion) question;
            for (int i = 0; i < mcq.getOptionCount(); i++) {
                if (i > 0) {
                    json.append(',');
                }
                json.append("{\"id\":\"").append(mcq.getOptionId(i))
                        .append("\",\"text\":\"").append(Json.escape(mcq.getOptionText(i)))
                        .append("\"}");
            }
        } else if (question instanceof studyquiz.model.OrderQuestion) {
            studyquiz.model.OrderQuestion order =
                    (studyquiz.model.OrderQuestion) question;
            String[] shuffledIds = order.shuffledItemIds();
            for (int i = 0; i < shuffledIds.length; i++) {
                if (i > 0) {
                    json.append(',');
                }
                int originalIndex = Integer.parseInt(shuffledIds[i]) - 1;
                json.append("{\"id\":\"").append(shuffledIds[i])
                        .append("\",\"text\":\"").append(Json.escape(order.getItem(originalIndex)))
                        .append("\"}");
            }
        }
        json.append("]}");
        return json.toString();
    }

    private String quizAnswer(User user, String body) throws ApiException {
        String sessionId = Json.textOf(body, "sessionId");
        String questionId = Json.textOf(body, "questionId");
        String answer = Json.textOf(body, "answer");
        try {
            QuizManager.AnswerResult result = quizzes.checkAnswer(user, sessionId,
                    questionId, answer);
            return "{\"correct\":" + result.correct
                    + ",\"correctAnswer\":\"" + Json.escape(result.correctAnswer)
                    + "\",\"correctOptionId\":"
                    + (result.correctOptionId == null
                        ? "null"
                        : "\"" + result.correctOptionId + "\"")
                    + ",\"explanation\":\"" + Json.escape(result.explanation)
                    + "\",\"pointsEarned\":" + result.pointsEarned + "}";
        } catch (QuestionNotFoundException error) {
            throw new ApiException(404, error.getMessage(), "QUESTION_NOT_FOUND");
        } catch (InvalidInputException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        }
    }

    private String quizFinish(User user, String body) throws ApiException {
        String sessionId = Json.textOf(body, "sessionId");
        try {
            Attempt attempt = quizzes.finishQuiz(user, sessionId);
            boolean member = user != null && user.isMember();
            String message = member
                    ? "Nice work! Your points were added to the leaderboard."
                    : "Sign up to earn points and appear on the leaderboard.";

            // The wrong questions, copied before the session was removed,
            // so the results page can offer a revision quiz.
            Question[] wrong = quizzes.lastWrongQuestions();
            StringBuilder wrongJson = new StringBuilder();
            for (int i = 0; i < wrong.length; i++) {
                if (wrongJson.length() > 0) {
                    wrongJson.append(',');
                }
                wrongJson.append("{\"text\":\"").append(Json.escape(wrong[i].getText()))
                        .append("\",\"correctAnswer\":\"")
                        .append(Json.escape(wrong[i].correctAnswerText()))
                        .append("\",\"explanation\":\"")
                        .append(Json.escape(wrong[i].getExplanation()))
                        .append("\"}");
            }

            return "{\"topic\":\"" + Json.escape(attempt.getTopic())
                    + "\",\"difficulty\":\"" + Json.escape(attempt.getDifficulty())
                    + "\",\"total\":" + attempt.getTotal()
                    + ",\"correct\":" + attempt.getCorrect()
                    + ",\"accuracy\":" + attempt.accuracy()
                    + ",\"secondsTaken\":" + attempt.getSecondsTaken()
                    + ",\"pointsEarned\":" + attempt.getPointsEarned()
                    + ",\"countsForLeaderboard\":" + member
                    + ",\"message\":\"" + Json.escape(message) + "\""
                    + ",\"wrongQuestions\":[" + wrongJson + "]}";
        } catch (QuestionNotFoundException error) {
            throw new ApiException(404, error.getMessage(), "QUESTION_NOT_FOUND");
        }
    }

    /* ---------- progress & leaderboard ---------- */

    private String progressJson(String id) {
        int quizzes = progress.quizCount(id);
        int answered = progress.questionsAnswered(id);
        int correct = progress.correctCount(id);
        int seconds = progress.studySeconds(id);
        double accuracy = progress.accuracy(id);

        Attempt[] history = progress.attemptsOf(id);
        StringBuilder historyJson = new StringBuilder();
        for (int i = 0; i < history.length; i++) {
            if (historyJson.length() > 0) {
                historyJson.append(',');
            }
            Attempt a = history[i];
            historyJson.append("{\"timestamp\":\"").append(a.getTimestamp())
                    .append("\",\"topic\":\"").append(Json.escape(a.getTopic()))
                    .append("\",\"difficulty\":\"").append(a.getDifficulty())
                    .append("\",\"mode\":\"").append(a.getMode())
                    .append("\",\"correct\":").append(a.getCorrect())
                    .append(",\"total\":").append(a.getTotal())
                    .append(",\"accuracy\":").append(a.accuracy())
                    .append(",\"secondsTaken\":").append(a.getSecondsTaken())
                    .append(",\"pointsEarned\":").append(a.getPointsEarned()).append("}");
        }

        // strongest / weakest topics
        String[][] strongest = topicAccuracy(id, 3, false);
        String[][] weakest = topicAccuracy(id, 3, true);
        String strongestJson = topicArrayJson(strongest);
        String weakestJson = topicArrayJson(weakest);

        // daily activity of the last 7 days
        String[] days = new String[7];
        int[] counts = new int[7];
        for (int d = 6; d >= 0; d--) {
            String day = minusDays(d);
            int questions = 0;
            for (int i = 0; i < history.length; i++) {
                if (history[i].getTimestamp().startsWith(day)) {
                    questions += history[i].getTotal();
                }
            }
            days[6 - d] = day;
            counts[6 - d] = questions;
        }
        StringBuilder daily = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (i > 0) {
                daily.append(',');
            }
            daily.append("{\"date\":\"").append(days[i]).append("\",\"questions\":")
                    .append(counts[i]).append("}");
        }

        // Knowledge Gap Tracker: full topic mastery breakdown + unresolved mistake counts
        String[][] masteryRows = progress.topicMastery(id, mistakes);
        StringBuilder masteryJson = new StringBuilder("[");
        for (int i = 0; i < masteryRows.length; i++) {
            if (i > 0) {
                masteryJson.append(',');
            }
            masteryJson.append("{\"topic\":\"").append(Json.escape(masteryRows[i][0]))
                    .append("\",\"accuracy\":").append(masteryRows[i][1])
                    .append(",\"band\":\"").append(Json.escape(masteryRows[i][2]))
                    .append("\",\"totalQuestions\":").append(masteryRows[i][3])
                    .append(",\"unresolvedMistakes\":").append(masteryRows[i][4]).append("}");
        }
        masteryJson.append("]");

        double avgSeconds = answered == 0 ? 0 : Math.round(seconds * 10.0 / answered) / 10.0;
        return "{\"totals\":{\"quizzes\":" + quizzes
                + ",\"questionsAnswered\":" + answered
                + ",\"correct\":" + correct
                + ",\"incorrect\":" + (answered - correct)
                + ",\"accuracy\":" + accuracy
                + ",\"avgSecondsPerQuestion\":" + avgSeconds
                + ",\"studySeconds\":" + seconds
                + "},\"unresolvedMistakes\":" + mistakes.unresolvedCount(id)
                + ",\"topicMastery\":" + masteryJson
                + ",\"strongestTopics\":" + strongestJson
                + ",\"weakestTopics\":" + weakestJson
                + ",\"dailyActivity\":[" + daily
                + "],\"history\":[" + historyJson + "]}";
    }

    /** [{topic, accuracy}, ...] JSON from the parallel-arrays result. */
    private String topicArrayJson(String[][] rows) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"topic\":\"").append(Json.escape(rows[i][0]))
                    .append("\",\"accuracy\":").append(rows[i][1]).append("}");
        }
        json.append("]");
        return json.toString();
    }

    /** Date string of today minus n days (java.time does the calendar math). */
    private String minusDays(int days) {
        return java.time.LocalDate.now().minusDays(days).toString();
    }

    /** Read ?period=daily|weekly|all from the request URL ("" = all). */
    private String periodOfQuery(HttpExchange exchange) {
        String query = exchange.getRequestURI().getQuery();
        if (query == null) {
            return "all";
        }
        // tiny query parse with String methods only
        String[] pairs = query.split("&");
        for (int i = 0; i < pairs.length; i++) {
            if (pairs[i].startsWith("period=")) {
                return pairs[i].substring("period=".length());
            }
        }
        return "all";
    }

    private String leaderboardJson(User user, String period) {
        String cleanPeriod = "daily".equals(period) || "weekly".equals(period)
                ? period : "all";
        String[][] entries = progress.leaderboard(users, 50, cleanPeriod);
        StringBuilder json = new StringBuilder("{\"period\":\"").append(cleanPeriod)
                .append("\",\"entries\":[");
        for (int i = 0; i < entries.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"rank\":").append(entries[i][0])
                    .append(",\"displayName\":\"").append(Json.escape(entries[i][1]))
                    .append("\",\"points\":").append(entries[i][2])
                    .append(",\"quizzes\":").append(entries[i][3]).append("}");
        }
        json.append("]");

        // "you" entry when the requester is a member (matched against the active period's points)
        String you = "null";
        if (user != null && user.isMember()) {
            String myPeriodPoints = String.valueOf(progress.pointsOf(user.getUserId(), cleanPeriod));
            for (int i = 0; i < entries.length; i++) {
                if (entries[i][1].equals(user.getDisplayName())
                        && entries[i][2].equals(myPeriodPoints)) {
                    you = "{\"rank\":" + entries[i][0] + ",\"points\":" + entries[i][2]
                            + ",\"quizzes\":" + entries[i][3] + "}";
                    break;
                }
            }
        }
        json.append(",\"you\":").append(you).append("}");
        return json.toString();
    }

    /** Total points of one user (loop over attempts). */
    private int pointsOf(String userId) {
        return progress.pointsOf(userId);
    }

    /* ---------- materials ---------- */

    private String materialsUpload(HttpExchange exchange, byte[] rawBody,
                                   Headers headers)
            throws ApiException {
        String userId = effectiveUserId(currentUser(headers), headers);
        String fileName = header(headers, "X-File-Name");
        if (fileName == null || fileName.isEmpty()) {
            fileName = "upload.txt";
        } else {
            try {
                fileName = java.net.URLDecoder.decode(fileName,
                        java.nio.charset.StandardCharsets.UTF_8);
            } catch (IllegalArgumentException error) {
                // keep the raw name when decoding fails
            }
        }
        byte[] bytes = rawBody == null ? new byte[0] : rawBody;
        try {
            StudyMaterial material = materials.store(userId, fileName, bytes);
            String fullText = materials.textOf(material);
            return "{\"materialId\":\"" + material.getMaterialId()
                    + "\",\"fileName\":\"" + Json.escape(material.getFileName())
                    + "\",\"kind\":\"" + material.getKind()
                    + "\",\"characters\":" + material.getCharacters()
                    + ",\"preview\":\"" + Json.escape(material.preview(fullText))
                    + "\",\"suggestedTopic\":\"" + Json.escape(material.suggestedTopic())
                    + "\"}";
        } catch (UnsupportedFileException error) {
            throw new ApiException(400, error.getMessage(), "UNSUPPORTED_FILE");
        } catch (InvalidInputException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        }
    }

    private String materialsList(String userId) {
        StudyMaterial[] items = materials.materialsOf(userId);
        StringBuilder json = new StringBuilder("{\"materials\":[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"materialId\":\"").append(items[i].getMaterialId())
                    .append("\",\"fileName\":\"").append(Json.escape(items[i].getFileName()))
                    .append("\",\"kind\":\"").append(items[i].getKind())
                    .append("\",\"characters\":").append(items[i].getCharacters())
                    .append(",\"uploadedAt\":\"").append(items[i].getUploadedAt())
                    .append("\"}");
        }
        json.append("]}");
        return json.toString();
    }

    private String materialsVideos(User user, String body) throws ApiException {
        String materialId = Json.textOf(body, "materialId");
        StudyMaterial material = materials.findById(materialId);
        if (material == null) {
            throw new ApiException(400, "Material not found. Upload it again.");
        }
        String ownerId = material.getUserId();
        String requesterId = user == null ? "" : user.getUserId();
        if (ownerId != null && !ownerId.isEmpty() && !ownerId.equals(requesterId)) {
            throw new ApiException(403, "You do not have access to that study material.", "FORBIDDEN");
        }
        try {
            String[][] suggestions = materials.videoSuggestions(ai(), material);
            StringBuilder json = new StringBuilder("{\"topic\":\"")
                    .append(Json.escape(material.suggestedTopic()))
                    .append("\",\"suggestions\":[");
            for (int i = 0; i < suggestions.length; i++) {
                if (i > 0) {
                    json.append(',');
                }
                json.append("{\"concept\":\"").append(Json.escape(suggestions[i][0]))
                        .append("\",\"why\":\"").append(Json.escape(suggestions[i][1]))
                        .append("\",\"title\":\"").append(Json.escape(suggestions[i][2]))
                        .append("\",\"watchUrl\":\"").append(Json.escape(suggestions[i][3]))
                        .append("\",\"thumbnailUrl\":\"").append(Json.escape(suggestions[i][4]))
                        .append("\",\"channel\":\"").append(Json.escape(suggestions[i][5]))
                        .append("\"}");
            }
            json.append("]}");
            return json.toString();
        } catch (AIServiceException error) {
            throw new ApiException(503, error.getMessage(), "AI_UNAVAILABLE");
        }
    }

    /** The shared AIHelper (reached through QuizManager's reference). */
    private studyquiz.ai.AIHelper ai() {
        return quizzes.ai();
    }

    /**
     * Learning video suggestions for a plain topic (no upload needed).
     * The URLs are YouTube SEARCH links built by Java with URLEncoder,
     * never AI-invented video links. No AI key is required.
     */
    private String topicVideos(String body) throws ApiException {
        String topic = Json.textOf(body, "topic");
        String[][] suggestions;
        try {
            suggestions = materials.topicVideoSuggestions(topic);
        } catch (IllegalArgumentException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        }
        StringBuilder json = new StringBuilder("{\"topic\":\"")
                .append(Json.escape(topic))
                .append("\",\"suggestions\":[");
        for (int i = 0; i < suggestions.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"concept\":\"").append(Json.escape(suggestions[i][0]))
                    .append("\",\"why\":\"").append(Json.escape(suggestions[i][1]))
                    .append("\",\"title\":\"").append(Json.escape(suggestions[i][2]))
                    .append("\",\"watchUrl\":\"").append(Json.escape(suggestions[i][3]))
                    .append("\",\"thumbnailUrl\":\"").append(Json.escape(suggestions[i][4]))
                    .append("\",\"channel\":\"").append(Json.escape(suggestions[i][5]))
                    .append("\"}");
        }
        json.append("]}");
        return json.toString();
    }

    private String reportProgress(User user) throws ApiException {
        String id = user == null ? "" : user.getUserId();
        String name = user == null ? "Guest" : user.getDisplayName();
        String fileName;
        try {
            fileName = progress.writeReport(id, name);
        } catch (studyquiz.exceptions.DataFileException error) {
            throw new ApiException(500, error.getMessage(), "DATA_FILE_ERROR");
        }
        String content = FileStore.readText(fileName);
        return "{\"fileName\":\"" + Json.escape(fileName)
                + "\",\"content\":\"" + Json.escape(content) + "\"}";
    }

    /* ---------- AI Personal Tutor ---------- */

    private String tutorAsk(String userId, String body) throws ApiException {
        String question = Json.textOf(body, "question");
        String topic = Json.textOf(body, "topic");
        String materialId = Json.textOf(body, "materialId");
        String mode = Json.textOf(body, "mode");
        String history = Json.textOf(body, "history");
        try {
            String[] result = tutor.askTutor(userId, question, topic, materialId, mode, history);
            String normalizedMode = "HINT".equalsIgnoreCase(mode) ? "HINT" : "EXPLAIN";
            return "{\"reply\":\"" + Json.escape(result[0])
                    + "\",\"contextLabel\":\"" + Json.escape(result[1])
                    + "\",\"mode\":\"" + normalizedMode + "\"}";
        } catch (InvalidInputException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        } catch (AIServiceException error) {
            throw new ApiException(503, error.getMessage(), "AI_UNAVAILABLE");
        }
    }

    /* ---------- AI Mistake Notebook ---------- */

    private String mistakesJson(String id, HttpExchange exchange) {
        String query = exchange.getRequestURI().getQuery();
        boolean includeResolved = query == null || query.indexOf("resolved=0") < 0;
        Mistake[] items = mistakes.mistakesOf(id, "", includeResolved);
        StringBuilder json = new StringBuilder("{\"mistakes\":[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"mistakeId\":\"").append(Json.escape(items[i].getMistakeId()))
                    .append("\",\"topic\":\"").append(Json.escape(items[i].getTopic()))
                    .append("\",\"difficulty\":\"").append(Json.escape(items[i].getDifficulty()))
                    .append("\",\"questionText\":\"").append(Json.escape(items[i].getQuestionText()))
                    .append("\",\"studentAnswer\":\"").append(Json.escape(items[i].getStudentAnswer()))
                    .append("\",\"correctAnswer\":\"").append(Json.escape(items[i].getCorrectAnswer()))
                    .append("\",\"explanation\":\"").append(Json.escape(items[i].getExplanation()))
                    .append("\",\"status\":\"").append(Json.escape(items[i].getStatus()))
                    .append("\",\"recordedAt\":\"").append(Json.escape(items[i].getRecordedAt()))
                    .append("\"}");
        }
        json.append("],\"unresolvedCount\":").append(mistakes.unresolvedCount(id)).append("}");
        return json.toString();
    }

    private String mistakeStatus(String id, String body) throws ApiException {
        String mistakeId = Json.textOf(body, "mistakeId");
        boolean resolved = Json.boolOf(body, "resolved", true);
        if (mistakes.setResolved(id, mistakeId, resolved)) {
            return "{\"updated\":true,\"unresolvedCount\":" + mistakes.unresolvedCount(id) + "}";
        }
        throw new ApiException(404, "That mistake entry was not found.", "MISTAKE_NOT_FOUND");
    }

    private String mistakeDelete(String id, String body) throws ApiException {
        String mistakeId = Json.textOf(body, "mistakeId");
        if (mistakes.delete(id, mistakeId)) {
            return "{\"deleted\":true,\"unresolvedCount\":" + mistakes.unresolvedCount(id) + "}";
        }
        throw new ApiException(404, "That mistake entry was not found.", "MISTAKE_NOT_FOUND");
    }

    /* ---------- Personalized AI Revision Planner ---------- */

    private String plannerJson(String id) {
        ExamGoal[] examList = planner.examsOf(id);
        RevisionTask[] taskList = planner.tasksOf(id, "");
        return "{\"exams\":" + examsArrayJson(examList)
                + ",\"tasks\":" + tasksArrayJson(taskList)
                + ",\"unresolvedMistakes\":" + mistakes.unresolvedCount(id) + "}";
    }

    private String plannerCreateExam(String id, String body) throws ApiException {
        String subject = Json.textOf(body, "subject");
        String examDate = Json.textOf(body, "examDate");
        int dailyMinutes = Json.intOf(body, "dailyMinutes", 120);
        String topics = Json.textOf(body, "topics");
        try {
            ExamGoal goal = planner.createExamAndPlan(id, subject, examDate, dailyMinutes,
                    topics, progress, mistakes);
            RevisionTask[] taskList = planner.tasksOf(id, goal.getExamId());
            return "{\"exam\":" + examObjectJson(goal)
                    + ",\"tasks\":" + tasksArrayJson(taskList) + "}";
        } catch (InvalidInputException error) {
            throw new ApiException(400, error.getMessage(), "INVALID_INPUT");
        }
    }

    private String plannerRegenerate(String id, String body) throws ApiException {
        String examId = Json.textOf(body, "examId");
        ExamGoal goal = planner.findExam(examId);
        if (goal == null || !goal.getUserId().equals(id)) {
            throw new ApiException(404, "Exam plan not found.", "EXAM_NOT_FOUND");
        }
        RevisionTask[] updated = planner.regeneratePlanForExam(id, goal, progress, mistakes);
        return "{\"tasks\":" + tasksArrayJson(updated) + "}";
    }

    private String plannerToggleTask(String id, String body) throws ApiException {
        String taskId = Json.textOf(body, "taskId");
        boolean done = Json.boolOf(body, "done", true);
        if (planner.setTaskDone(id, taskId, done)) {
            return "{\"updated\":true}";
        }
        throw new ApiException(404, "Revision task not found.", "TASK_NOT_FOUND");
    }

    private String plannerDeleteExam(String id, String body) throws ApiException {
        String examId = Json.textOf(body, "examId");
        if (planner.deleteExam(id, examId)) {
            return "{\"deleted\":true}";
        }
        throw new ApiException(404, "Exam plan not found.", "EXAM_NOT_FOUND");
    }

    private String plannerAdvice(String id, String body) throws ApiException {
        String examId = Json.textOf(body, "examId");
        ExamGoal goal = planner.findExam(examId);
        if (goal == null || !goal.getUserId().equals(id)) {
            throw new ApiException(404, "Exam plan not found.", "EXAM_NOT_FOUND");
        }
        try {
            RevisionTask[] current = planner.tasksOf(id, goal.getExamId());
            String advice = planner.aiStudyAdvice(ai(), goal, current, mistakes.unresolvedCount(id));
            return "{\"advice\":\"" + Json.escape(advice.trim()) + "\"}";
        } catch (AIServiceException error) {
            throw new ApiException(503, error.getMessage(), "AI_UNAVAILABLE");
        }
    }

    private String examObjectJson(ExamGoal goal) {
        return "{\"examId\":\"" + Json.escape(goal.getExamId())
                + "\",\"subject\":\"" + Json.escape(goal.getSubject())
                + "\",\"examDate\":\"" + Json.escape(goal.getExamDate())
                + "\",\"daysLeft\":" + RevisionPlannerManager.daysUntil(goal.getExamDate())
                + ",\"dailyMinutes\":" + goal.getDailyMinutes()
                + ",\"topics\":\"" + Json.escape(goal.getTopicsCsv())
                + "\",\"createdAt\":\"" + Json.escape(goal.getCreatedAt()) + "\"}";
    }

    private String examsArrayJson(ExamGoal[] list) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < list.length; i++) {
            if (i > 0) { json.append(','); }
            json.append(examObjectJson(list[i]));
        }
        json.append("]");
        return json.toString();
    }

    private String tasksArrayJson(RevisionTask[] list) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < list.length; i++) {
            if (i > 0) { json.append(','); }
            RevisionTask t = list[i];
            json.append("{\"taskId\":\"").append(Json.escape(t.getTaskId()))
                    .append("\",\"examId\":\"").append(Json.escape(t.getExamId()))
                    .append("\",\"topic\":\"").append(Json.escape(t.getTopic()))
                    .append("\",\"minutes\":").append(t.getMinutes())
                    .append(",\"priority\":\"").append(Json.escape(t.getPriority()))
                    .append("\",\"reason\":\"").append(Json.escape(t.getReason()))
                    .append("\",\"done\":").append(t.isDone())
                    .append(",\"plannedDate\":\"").append(Json.escape(t.getPlannedDate()))
                    .append("\"}");
        }
        json.append("]");
        return json.toString();
    }

    /* ---------- error type ---------- */

    /** One API error with an HTTP status, message and optional code. */
    public static class ApiException extends Exception {
        public final int status;
        public final String code;

        public ApiException(int status, String message) {
            this(status, message, null);
        }

        public ApiException(int status, String message, String code) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }
}
