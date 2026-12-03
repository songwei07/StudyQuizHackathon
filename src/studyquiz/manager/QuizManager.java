package studyquiz.manager;


import studyquiz.ai.AIHelper;
import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.exceptions.QuestionNotFoundException;
import studyquiz.model.Attempt;
import studyquiz.model.FIBQuestion;
import studyquiz.model.FlaggedQuestion;
import studyquiz.model.MCQQuestion;
import studyquiz.model.OrderQuestion;
import studyquiz.model.Question;
import studyquiz.model.QuizSession;
import studyquiz.model.StudyMaterial;
import studyquiz.model.User;
import studyquiz.util.FileStore;

/**
 * QuizManager.java
 * The heart of StudyQuiz: creates quiz sessions from three sources
 * (AI, saved BANK questions, uploaded MATERIAL), checks every answer,
 * and finishes the quiz with the final score.
 *
 * Active sessions live in a plain array with a counter (assignment rule).
 * All scoring rules live HERE in Java - the browser only displays.
 */
public class QuizManager {

    private static final int MAX_SESSIONS = 100;

    /** Active session array + counter (STRICT assignment rule). */
    private QuizSession[] sessions;
    private int sessionCount;

    private final QuestionBank bank;
    private final ProgressManager progress;
    private final MaterialManager materials;
    private final AIHelper ai;
    private final MistakeManager mistakes;

    public QuizManager(QuestionBank bank, ProgressManager progress,
                       MaterialManager materials, AIHelper ai) {
        this(bank, progress, materials, ai, null);
    }

    public QuizManager(QuestionBank bank, ProgressManager progress,
                       MaterialManager materials, AIHelper ai, MistakeManager mistakes) {
        this.bank = bank;
        this.progress = progress;
        this.materials = materials;
        this.ai = ai;
        this.mistakes = mistakes;
        this.sessions = new QuizSession[MAX_SESSIONS];
        this.sessionCount = 0;
    }

    /* ================= starting a quiz ================= */

    /**
     * Start a new quiz. Quizzes come from the AI or from uploaded
     * material; there is no saved-question source.
     * config fields: source (AI/MATERIAL), topic, materialId,
     * difficulty (EASY/MEDIUM/HARD/ANY), count (5-20), timed.
     * Throws AIServiceException when the AI cannot be used, and
     * InvalidInputException for bad input.
     */
    public QuizSession startQuiz(User user, String source, String topic,
                                 String materialId, String difficulty, int count, boolean timed)
            throws AIServiceException, InvalidInputException {

        String cleanSource = source == null ? "AI" : source.toUpperCase();
        String cleanDifficulty = difficulty == null || difficulty.trim().isEmpty()
                ? "ANY" : difficulty.trim().toUpperCase();
        if (!cleanDifficulty.equals("EASY") && !cleanDifficulty.equals("MEDIUM")
                && !cleanDifficulty.equals("HARD") && !cleanDifficulty.equals("ANY")) {
            throw new InvalidInputException("Unknown difficulty: " + difficulty);
        }
        if (count < 5 || count > 20) {
            throw new InvalidInputException("Choose between 5 and 20 questions.");
        }
        if (cleanSource.equals("MATERIAL")) {
            if (materialId == null || materials.findById(materialId) == null) {
                throw new InvalidInputException("Upload a study file first.");
            }
        } else if (cleanSource.equals("WRONG")) {
            // Revision quiz: the topic field carries the wrong-question
            // data collected by the results page.
            if (topic == null || topic.trim().isEmpty()) {
                throw new InvalidInputException(
                        "No wrong questions to revise. Finish a quiz first.");
            }
        } else {
            if (topic == null || topic.trim().isEmpty()) {
                throw new InvalidInputException("Please enter a topic.");
            }
        }

        Question[] chosen;
        if (cleanSource.equals("MATERIAL")) {
            StudyMaterial material = materials.findById(materialId);
            chosen = generateFromMaterial(material, cleanDifficulty, count);
        } else if (cleanSource.equals("WRONG")) {
            chosen = generateRevision(topic, cleanDifficulty, count);
        } else {
            chosen = generateWithAi(topic, cleanDifficulty, count);
        }

        String sessionId = "S" + System.currentTimeMillis();
        // A request without a valid user id still works: it plays as an
        // anonymous guest whose history cannot be tracked.
        String userId = user == null ? "anon" : user.getUserId();
        // The session's display topic: revision quizzes get a clean
        // "Revision" label instead of the raw wrong-question data.
        String displayTopic;
        if (cleanSource.equals("MATERIAL")) {
            displayTopic = materials.findById(materialId).suggestedTopic();
        } else if (cleanSource.equals("WRONG")) {
            displayTopic = "Revision quiz";
        } else {
            displayTopic = topic.trim();
        }
        QuizSession session = new QuizSession(sessionId, userId, chosen,
                displayTopic, cleanDifficulty, timed, cleanSource, materialId);
        addSession(session);
        return session;
    }

    /** Register a new active session. */
    private synchronized void addSession(QuizSession session) {
        // Full? drop the oldest session (it was abandoned long ago).
        if (sessionCount >= MAX_SESSIONS) {
            for (int i = 1; i < sessionCount; i++) {
                sessions[i - 1] = sessions[i];
            }
            sessions[MAX_SESSIONS - 1] = null;
            sessionCount--;
        }
        sessions[sessionCount] = session;
        sessionCount++;
    }

    /** Find an active session by id (loop search). */
    public synchronized QuizSession findSession(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        for (int i = 0; i < sessionCount; i++) {
            if (sessions[i].getSessionId().equals(sessionId)) {
                return sessions[i];
            }
        }
        return null;
    }

    /** Remove a session from the active array (loop-based delete). */
    private synchronized void removeSession(String sessionId) {
        for (int i = 0; i < sessionCount; i++) {
            if (sessions[i].getSessionId().equals(sessionId)) {
                for (int j = i + 1; j < sessionCount; j++) {
                    sessions[j - 1] = sessions[j];
                }
                sessions[sessionCount - 1] = null;
                sessionCount--;
                return;
            }
        }
    }

    /* ================= answer checking ================= */

    /**
     * Result of checking one answer. Fields are read by the HTTP layer
     * to build the JSON reply.
     */
    public static class AnswerResult {
        public final boolean correct;
        public final String correctAnswer;
        public final String correctOptionId;
        public final String explanation;
        public final int pointsEarned;

        AnswerResult(boolean correct, String correctAnswer, String correctOptionId,
                     String explanation, int pointsEarned) {
            this.correct = correct;
            this.correctAnswer = correctAnswer;
            this.correctOptionId = correctOptionId;
            this.explanation = explanation;
            this.pointsEarned = pointsEarned;
        }
    }

    /**
     * Check one answer and update the session score.
     * Throws QuestionNotFoundException for an unknown session/question
     * or a double answer attempt, and InvalidInputException when the
     * answer text itself is unusable.
     */
    public AnswerResult checkAnswer(User user, String sessionId, String questionId, String answer)
            throws QuestionNotFoundException, InvalidInputException {
        QuizSession session = findSession(sessionId);
        if (session == null) {
            throw new QuestionNotFoundException(
                    "This quiz session has expired. Please start a new quiz.");
        }
        int index = session.indexOfQuestion(questionId);
        if (index < 0) {
            throw new QuestionNotFoundException("That question is not part of this quiz.");
        }
        Question question = session.getQuestion(index);
        if (session.isAnswered(index)) {
            throw new InvalidInputException("This question was already answered.");
        }

        boolean correct = question.isCorrect(answer == null ? "" : answer.trim());
        boolean member = user != null && user.isMember();
        int points = correct && member ? question.points() : 0;
        session.recordAnswer(index, correct, member);

        // Instant feedback: when the answer is wrong, try to get an AI
        // explanation of WHY the chosen answer is wrong. If the AI is
        // unavailable (missing key, no internet, API error) we fall back
        // to the explanation stored with the question - the app must
        // never crash or hang because of AI problems.
        String explanation = question.getExplanation();
        if (!correct) {
            explanation = aiWrongAnswerExplanation(question, answer, explanation);
            // Auto-save every wrong answer to the student's AI Mistake Notebook.
            if (mistakes != null) {
                String ownerId = user == null ? session.getUserId() : user.getUserId();
                String topicName = question.getTopic() == null || question.getTopic().isEmpty()
                        ? session.getTopic() : question.getTopic();
                mistakes.record(ownerId, topicName, question.getDifficulty(),
                        question.getText(), answer, question.correctAnswerText(), explanation);
            }
        }

        return new AnswerResult(correct, question.correctAnswerText(),
                question.correctOptionId(), explanation, points);
    }

    /**
     * Ask the AI to explain why the student's answer is wrong and what
     * the correct answer is. Returns the AI text on success (it is also
     * logged to ai_log.txt by AIHelper), or the stored explanation as
     * fallback when AIServiceException is thrown. Never throws.
     */
    private String aiWrongAnswerExplanation(Question question, String givenAnswer,
                                           String fallback) {
        String prompt = "A student answered a quiz question wrongly. Explain in 2-3 short "
                + "sentences why their answer is wrong and what the correct answer is. "
                + "Be friendly and encouraging. Use plain text only: no markdown, no LaTeX, no emoji.\n"
                + "Question: " + question.getText() + "\n"
                + "Student's answer: " + (givenAnswer == null ? "(empty)" : givenAnswer) + "\n"
                + "Correct answer: " + question.correctAnswerText() + "\n"
                + "Explanation of the correct answer: " + question.getExplanation();
        try {
            String aiText = ai.ask(prompt);
            if (aiText != null && !aiText.trim().isEmpty()) {
                return cleanAiText(aiText);
            }
            return fallback;
        } catch (AIServiceException error) {
            // AI unavailable: the stored explanation is the fallback.
            return fallback;
        }
    }

    /* ================= finishing ================= */

    /**
     * Finish a quiz: compute the summary, save the attempt to history
     * and remove the session. The questions the student got wrong are
     * copied BEFORE the session is removed, so the results page can
     * offer a revision quiz on exactly those.
     */
    public Attempt finishQuiz(User user, String sessionId) throws QuestionNotFoundException {
        QuizSession session = findSession(sessionId);
        if (session == null) {
            throw new QuestionNotFoundException(
                    "This quiz session has expired. Please start a new quiz.");
        }
        // Copy the wrong questions out while the session still exists.
        this.lastWrongQuestions = session.wrongQuestions();

        boolean member = user != null && user.isMember();
        int bonus = member ? 5 : 0; // finishing bonus for members
        int totalPoints = session.getPointsEarned() + bonus;

        Attempt attempt = new Attempt(FileStore.timestamp(),
                user == null ? "anon" : user.getUserId(),
                session.getTopic(),
                "ANY".equals(session.getDifficulty()) ? "MIXED" : session.getDifficulty(),
                session.isTimed() ? "TIMED" : "UNTIMED",
                session.getCorrectCount(), session.getQuestionCount(),
                session.elapsedSeconds(), totalPoints);
        progress.addAttempt(attempt);
        removeSession(sessionId);
        return attempt;
    }

    /**
     * The wrong questions of the quiz that was finished LAST (same
     * user thread). Read by the HTTP layer right after finishQuiz;
     * replaced by every new finish.
     */
    private Question[] lastWrongQuestions = new Question[0];

    /** The wrong questions of the most recently finished quiz. */
    public Question[] lastWrongQuestions() {
        return lastWrongQuestions;
    }

    /* ================= AI generation ================= */

    /**
     * Ask the AI to generate questions about a topic.
     * The AI writes a fixed line format that we parse with String methods.
     */
    private Question[] generateWithAi(String topic, String difficulty, int count)
            throws AIServiceException {
        String prompt = "Create " + count + " quiz questions about the topic \""
                + topic + "\" for university students.\n"
                + "Difficulty: " + ("ANY".equals(difficulty) ? "mixed" : difficulty.toLowerCase()) + ".\n"
                + "Use all three question types: MCQ (multiple choice), FIB (fill in the blank) "
                + "and ORDER (arrange items correctly).\n"
                + "Answer with exactly " + count + " lines, nothing else. Each line must follow "
                + "one of these formats exactly:\n"
                + "MCQ | question text | explanation | option1 ; option2 ; option3 ; option4  "
                + "(option1 is the CORRECT answer; add a 5th option if useful)\n"
                + "FIB | question text with ______ blank | explanation | accepted answer\n"
                + "ORDER | question text | explanation | item1 ; item2 ; item3 ; item4 (items in "
                + "the CORRECT order)\n"
                + "Every line: one question. No numbering, no extra commentary. "
                + "For multi-line code inside question text, separate code lines with /N/ so each statement displays row by row. "
                + "For math symbols, use clean Unicode (², ³, √, π, θ, ≤, ≥, ≠, ×, ÷, ±, →). No markdown symbols, no LaTeX, no emoji.";
        String reply = ai.ask(prompt);
        Question[] generated = parseAiQuestions(reply, topic, count);
        if (generated.length < 5) {
            throw new AIServiceException(
                    "The AI returned too few valid questions. Please try again.");
        }
        return generated;
    }

    /**
     * Revision quiz: the AI writes NEW questions that test the SAME
     * concepts as the questions this student answered wrongly. The
     * topic parameter carries the wrong-question data (question text
     * and correct answer, one per line) collected at quiz finish.
     */
    private Question[] generateRevision(String wrongData, String difficulty, int count)
            throws AIServiceException {
        String data = wrongData.length() > 8000 ? wrongData.substring(0, 8000) : wrongData;
        String prompt = "A university student answered these quiz questions WRONGLY. "
                + "Create " + count + " NEW questions that test the SAME concepts and "
                + "knowledge as these, so the student can revise them. Do not copy the "
                + "questions: rephrase and test the same ideas from different angles.\n"
                + "Questions the student got wrong (format: question -> correct answer):\n"
                + data + "\n\n"
                + "Difficulty: " + ("ANY".equals(difficulty) ? "mixed" : difficulty.toLowerCase()) + ".\n"
                + "Answer with exactly " + count + " lines, nothing else. Each line must follow "
                + "one of these formats exactly:\n"
                + "MCQ | question text | explanation | option1 ; option2 ; option3 ; option4  "
                + "(option1 is the CORRECT answer; add a 5th option if useful)\n"
                + "FIB | question text with ______ blank | explanation | accepted answer\n"
                + "ORDER | question text | explanation | item1 ; item2 ; item3 ; item4 (items in "
                + "the CORRECT order)\n"
                + "Every line: one question. No numbering, no extra commentary. "
                + "For multi-line code inside question text, separate code lines with /N/ so each statement displays row by row. "
                + "For math symbols, use clean Unicode (², ³, √, π, θ, ≤, ≥, ≠, ×, ÷, ±, →). No markdown symbols, no LaTeX, no emoji.";
        String reply = ai.ask(prompt);
        Question[] generated = parseAiQuestions(reply, "Revision", count);
        if (generated.length < 5) {
            throw new AIServiceException(
                    "The AI returned too few valid questions. Please try again.");
        }
        return generated;
    }

    /** Generate questions from an uploaded study material. */
    private Question[] generateFromMaterial(StudyMaterial material, String difficulty, int count)
            throws AIServiceException {        String text = materials.textOf(material);
        String excerpt = text.length() > 8000 ? text.substring(0, 8000) : text;
        String prompt = "Create " + count + " quiz questions based ONLY on this study material:\n"
                + excerpt + "\n\n"
                + "Difficulty: " + ("ANY".equals(difficulty) ? "mixed" : difficulty.toLowerCase()) + ".\n"
                + "Answer with exactly " + count + " lines, nothing else. Each line must follow "
                + "one of these formats exactly:\n"
                + "MCQ | question text | explanation | option1 ; option2 ; option3 ; option4  "
                + "(option1 is the CORRECT answer)\n"
                + "FIB | question text with ______ blank | explanation | accepted answer\n"
                + "ORDER | question text | explanation | item1 ; item2 ; item3 ; item4 (items in "
                + "the CORRECT order)\n"
                + "Every line: one question. No numbering, no extra commentary. "
                + "For multi-line code inside question text, separate code lines with /N/ so each statement displays row by row. "
                + "For math symbols, use clean Unicode (², ³, √, π, θ, ≤, ≥, ≠, ×, ÷, ±, →). No markdown symbols, no LaTeX, no emoji.";
        String reply = ai.ask(prompt);
        Question[] generated = parseAiQuestions(reply, material.suggestedTopic(), count);
        if (generated.length < 5) {
            throw new AIServiceException(
                    "The AI returned too few valid questions. Please try again.");
        }
        return generated;
    }

    /**
     * Parse the AI reply into Question objects.
     * Lines look like:  MCQ | text | explanation | a ; b ; c ; d
     * Bad lines are skipped; the loop-based parse only uses String methods.
     */
    private Question[] parseAiQuestions(String reply, String topic, int count) {
        Question[] parsed = new Question[count];
        int parsedCount = 0;
        String[] lines = reply.split("\n");
        for (int i = 0; i < lines.length && parsedCount < count; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            Question question = parseAiLine(line, topic, parsedCount + 1);
            if (question != null) {
                parsed[parsedCount] = question;
                parsedCount++;
            }
        }
        Question[] exact = new Question[parsedCount];
        for (int i = 0; i < parsedCount; i++) {
            exact[i] = parsed[i];
        }
        return exact;
    }

    /**
     * Clean AI text for display: strip markdown emphasis (*, **, _),
     * LaTeX commands (\frac, \theta, \pi etc), wrapping $ signs,
     * backslash escapes, and emoji. Plain String replacements only.
     */
    private String cleanAiText(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw;
        // markdown emphasis around words: **bold** or *italic* -> inner text
        text = text.replaceAll("\\*\\*([^*]+)\\*\\*", "$1");
        text = text.replaceAll("\\*([^*]+)\\*", "$1");
        text = text.replaceAll("_([^_]{2,})_", "$1");
        // LaTeX delimiters
        text = text.replace("$$", "").replace("$", "");
        // Decode /N/ code line-break markers back to real newlines for row-by-row display
        text = text.replace("/N/", "\n").replace("\\n", "\n");
        // common LaTeX commands -> crisp Unicode math symbols
        text = text.replaceAll("\\\\frac\\{([^}]+)\\}\\{([^}]+)\\}", "($1 / $2)");
        text = text.replaceAll("\\\\sqrt\\{([^}]+)\\}", "√($1)");
        text = text.replace("\\frac", "/");
        text = text.replace("\\theta", "θ");
        text = text.replace("\\pi", "π");
        text = text.replace("\\alpha", "α");
        text = text.replace("\\beta", "β");
        text = text.replace("\\gamma", "γ");
        text = text.replace("\\Delta", "Δ");
        text = text.replace("\\sum", "∑");
        text = text.replace("\\int", "∫");
        text = text.replace("\\sqrt", "√");
        text = text.replace("\\times", "×");
        text = text.replace("\\cdot", "·");
        text = text.replace("\\div", "÷");
        text = text.replace("\\pm", "±");
        text = text.replace("\\leq", "≤");
        text = text.replace("\\le", "≤");
        text = text.replace("\\geq", "≥");
        text = text.replace("\\ge", "≥");
        text = text.replace("\\neq", "≠");
        text = text.replace("\\approx", "≈");
        text = text.replace("\\rightarrow", "→");
        text = text.replace("\\infty", "∞");
        text = text.replace("\\%", "%");
        // leftover stray backslash commands (\anything -> the word)
        text = text.replaceAll("\\\\([A-Za-z]+)", "$1");
        text = text.replace("\\{", "{").replace("\\}", "}");
        // emoji ranges (rocket, sparkles, faces, hands, symbols)
        text = text.replaceAll("[\uD83D\uDE00-\uD83E\uDDFF\u2600-\u27BF\uFE0F]", "");
        return text.trim();
    }

    /** Parse ONE AI line into a Question of the right subclass. */
    private Question parseAiLine(String line, String topic, int number) {
        String[] parts = line.split("\\|");
        if (parts.length < 4) {
            return null;
        }
        String type = parts[0].trim().toUpperCase();
        String text = cleanAiText(parts[1]);
        String explanation = cleanAiText(parts[2]);
        String payload = cleanAiText(joinTail(parts));
        String id = "A" + System.currentTimeMillis() % 100000000 + "_" + number;
        String difficulty = "MEDIUM";

        if (type.equals("MCQ")) {
            String[] options = payload.split(";");
            if (options.length < 2 || text.isEmpty()) {
                return null;
            }
            // No explicit letter: the constructor shuffles the options
            // and places the correct answer on a random letter.
            return new MCQQuestion(id, topic, difficulty, text, explanation, payload, null);
        }
        if (type.equals("FIB")) {
            if (text.isEmpty() || payload.trim().isEmpty()) {
                return null;
            }
            return new FIBQuestion(id, topic, difficulty, text, explanation, payload);
        }
        if (type.equals("ORDER")) {
            String[] items = payload.split(";");
            if (items.length < 3 || text.isEmpty()) {
                return null;
            }
            return new OrderQuestion(id, topic, difficulty, text, explanation, payload);
        }
        return null;
    }

    /** Re-join fields 3..n (the payload can itself contain | rarely). */
    private String joinTail(String[] parts) {
        StringBuilder payload = new StringBuilder();
        for (int i = 3; i < parts.length; i++) {
            if (payload.length() > 0) {
                payload.append('|');
            }
            payload.append(parts[i].trim());
        }
        return payload.toString();
    }

    /** The shared AIHelper (used by the HTTP layer for video suggestions). */
    public AIHelper ai() {
        return ai;
    }

    /**
     * Flag one question of an ACTIVE session for later review.
     * The question text and correct answer are copied into the flag so
     * the review works after the session is gone. Returns false when
     * this user already flagged this question.
     */
    public boolean flagQuestion(FlagManager flagManager, String userId, String sessionId,
                                String questionId) throws QuestionNotFoundException {
        QuizSession session = findSession(sessionId);
        if (session == null) {
            throw new QuestionNotFoundException(
                    "This quiz session has expired. Please start a new quiz.");
        }
        int index = session.indexOfQuestion(questionId);
        if (index < 0) {
            throw new QuestionNotFoundException("That question is not part of this quiz.");
        }
        Question question = session.getQuestion(index);
        String flagId = "F" + System.currentTimeMillis();
        FlaggedQuestion flag = new FlaggedQuestion(flagId,
                userId == null ? "anon" : userId,
                question.getId(), question.getTopic(), question.getDifficulty(),
                question.getText(), question.correctAnswerText(), FileStore.timestamp());
        return flagManager.add(flag);
    }
}
