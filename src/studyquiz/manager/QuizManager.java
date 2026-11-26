package studyquiz.manager;


import studyquiz.ai.AIHelper;
import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.exceptions.QuestionNotFoundException;
import studyquiz.model.Attempt;
import studyquiz.model.FIBQuestion;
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

    public QuizManager(QuestionBank bank, ProgressManager progress,
                       MaterialManager materials, AIHelper ai) {
        this.bank = bank;
        this.progress = progress;
        this.materials = materials;
        this.ai = ai;
        this.sessions = new QuizSession[MAX_SESSIONS];
        this.sessionCount = 0;
    }

    /* ================= starting a quiz ================= */

    /**
     * Start a new quiz.
     * config fields: source (AI/BANK/MATERIAL), topic, materialId,
     * difficulty (EASY/MEDIUM/HARD/ANY), count (5-20), timed.
     * Throws AIServiceException for AI/MATERIAL sources when the AI
     * cannot be used, and InvalidInputException for bad input.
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
        } else if (topic == null || topic.trim().isEmpty()) {
            throw new InvalidInputException("Please enter a topic.");
        }

        Question[] chosen;
        if (cleanSource.equals("BANK")) {
            chosen = pickFromBank(topic, cleanDifficulty, count);
            if (chosen.length == 0) {
                throw new InvalidInputException(
                        "No saved questions match that topic. Try AI generation or upload your study materials.");
            }
        } else if (cleanSource.equals("MATERIAL")) {
            StudyMaterial material = materials.findById(materialId);
            chosen = generateFromMaterial(material, cleanDifficulty, count);
        } else {
            chosen = generateWithAi(topic, cleanDifficulty, count);
        }

        String sessionId = "S" + System.currentTimeMillis();
        // A request without a valid user id still works: it plays as an
        // anonymous guest whose history cannot be tracked.
        String userId = user == null ? "anon" : user.getUserId();
        QuizSession session = new QuizSession(sessionId, userId, chosen,
                cleanSource.equals("MATERIAL")
                        ? materials.findById(materialId).suggestedTopic()
                        : topic.trim(),
                cleanDifficulty, timed, cleanSource, materialId);
        addSession(session);
        return session;
    }

    /** Register a new active session. */
    private void addSession(QuizSession session) {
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
    public QuizSession findSession(String sessionId) {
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
    private void removeSession(String sessionId) {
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
                + "Be friendly and encouraging.\n"
                + "Question: " + question.getText() + "\n"
                + "Student's answer: " + (givenAnswer == null ? "(empty)" : givenAnswer) + "\n"
                + "Correct answer: " + question.correctAnswerText() + "\n"
                + "Explanation of the correct answer: " + question.getExplanation();
        try {
            String aiText = ai.ask(prompt);
            if (aiText != null && !aiText.trim().isEmpty()) {
                return aiText.trim();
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
     * and remove the session.
     */
    public Attempt finishQuiz(User user, String sessionId) throws QuestionNotFoundException {
        QuizSession session = findSession(sessionId);
        if (session == null) {
            throw new QuestionNotFoundException(
                    "This quiz session has expired. Please start a new quiz.");
        }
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

    /* ================= question selection ================= */

    /** Pick questions from the saved bank, preferring the difficulty. */
    private Question[] pickFromBank(String topic, String difficulty, int count) {
        Question[] matches = bank.findByTopic(topic, 100);
        // Difficulty filter (ANY keeps everything).
        if (!difficulty.equals("ANY")) {
            int kept = 0;
            for (int i = 0; i < matches.length; i++) {
                if (matches[i].getDifficulty().equals(difficulty)) {
                    matches[kept] = matches[i];
                    kept++;
                }
            }
            if (kept >= count) {
                Question[] exact = new Question[kept];
                for (int i = 0; i < kept; i++) {
                    exact[i] = matches[i];
                }
                matches = exact;
            }
            // else keep the wider set so the quiz still has enough questions
        }
        // shuffle then take the first count
        shuffle(matches);
        return take(matches, count);
    }

    /** Fisher-Yates shuffle on the array itself. */
    private void shuffle(Question[] array) {
        for (int i = array.length - 1; i > 0; i--) {
            int j = (int) (Math.random() * (i + 1));
            Question temp = array[i];
            array[i] = array[j];
            array[j] = temp;
        }
    }

    /** First n items as a fresh exact-size array. */
    private Question[] take(Question[] array, int n) {
        int size = Math.min(n, array.length);
        Question[] result = new Question[size];
        for (int i = 0; i < size; i++) {
            result[i] = array[i];
        }
        return result;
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
                + "Every line: one question. No numbering, no extra commentary.";
        String reply = ai.ask(prompt);
        Question[] generated = parseAiQuestions(reply, topic, count);
        if (generated.length < 5) {
            throw new AIServiceException(
                    "The AI returned too few valid questions. Please try again.");
        }
        return generated;
    }

    /** Generate questions from an uploaded study material. */
    private Question[] generateFromMaterial(StudyMaterial material, String difficulty, int count)
            throws AIServiceException {
        String text = materials.textOf(material);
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
                + "Every line: one question. No numbering, no extra commentary.";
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

    /** Parse ONE AI line into a Question of the right subclass. */
    private Question parseAiLine(String line, String topic, int number) {
        String[] parts = line.split("\\|");
        if (parts.length < 4) {
            return null;
        }
        String type = parts[0].trim().toUpperCase();
        String text = parts[1].trim();
        String explanation = parts[2].trim();
        String payload = joinTail(parts);
        String id = "A" + System.currentTimeMillis() % 100000000 + "_" + number;
        String difficulty = "MEDIUM";

        if (type.equals("MCQ")) {
            String[] options = payload.split(";");
            if (options.length < 2 || text.isEmpty()) {
                return null;
            }
            return new MCQQuestion(id, topic, difficulty, text, explanation, payload, "A");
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

    /** Save AI-generated questions into the bank for future reuse. */
    public int saveToBank(Question[] questions) {
        int saved = 0;
        for (int i = 0; i < questions.length; i++) {
            if (bank.add(questions[i])) {
                saved++;
            }
        }
        return saved;
    }
}
