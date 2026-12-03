package studyquiz.model;

/**
 * QuizSession.java
 * One quiz that is currently being played. The session keeps the chosen
 * questions, which ones were already answered, and the running score.
 * The browser never receives the correct answers - every "Check answer"
 * comes to the backend, which is the only place scoring happens.
 */
public class QuizSession {

    /** Unique session id, e.g. "S1732612345678". */
    private final String sessionId;

    /** The user playing this quiz. */
    private final String userId;

    /** Questions chosen for this session (plain array + counter). */
    private final Question[] questions;
    private final int questionCount;

    /** True when the answer to each question was already checked. */
    private final boolean[] answered;

    /** True when each answered question was answered CORRECTLY. */
    private final boolean[] correct;

    /** The topic, difficulty and source this quiz was started with. */
    private final String topic;
    private final String difficulty;
    private final boolean timed;

    /** Where the questions came from: AI, BANK or MATERIAL. */
    private final String source;

    /** For MATERIAL quizzes: the id of the uploaded material used. */
    private final String materialId;

    /** Real start time in milliseconds; Java measures the real time. */
    private final long startedAt;

    /** Running totals kept by the backend. */
    private int correctCount;
    private int pointsEarned;

    public QuizSession(String sessionId, String userId, Question[] questions,
                       String topic, String difficulty, boolean timed,
                       String source, String materialId) {
        this.sessionId = sessionId;
        this.userId = userId;
        this.questions = questions;
        this.questionCount = questions.length;
        this.answered = new boolean[questionCount];
        this.correct = new boolean[questionCount];
        this.topic = topic;
        this.difficulty = difficulty;
        this.timed = timed;
        this.source = source;
        this.materialId = materialId;
        this.startedAt = System.currentTimeMillis();
        this.correctCount = 0;
        this.pointsEarned = 0;
    }

    public String getSessionId() { return sessionId; }
    public String getUserId() { return userId; }
    public int getQuestionCount() { return questionCount; }
    public Question getQuestion(int index) { return questions[index]; }
    public String getTopic() { return topic; }
    public String getDifficulty() { return difficulty; }
    public boolean isTimed() { return timed; }
    public String getSource() { return source; }
    public String getMaterialId() { return materialId; }
    public int getCorrectCount() { return correctCount; }
    public int getPointsEarned() { return pointsEarned; }
    public long getStartedAt() { return startedAt; }

    /** Time limit for the whole quiz (60 seconds per question), 0 = untimed. */
    public int getTimeLimitSeconds() {
        return timed ? questionCount * 60 : 0;
    }

    /** Seconds elapsed since the quiz started (whole seconds). */
    public int elapsedSeconds() {
        return Math.max(1, (int) ((System.currentTimeMillis() - startedAt) / 1000));
    }

    /** Find a question by id; returns its index, or -1 when absent. */
    public int indexOfQuestion(String questionId) {
        for (int i = 0; i < questionCount; i++) {
            if (questions[i].getId().equals(questionId)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Record a checked answer and update the score.
     * Returns true the first time this question is answered; false when
     * it was already answered before (no double scoring).
     */
    public boolean recordAnswer(int questionIndex, boolean correctAnswer, boolean member) {
        if (questionIndex < 0 || questionIndex >= questionCount || answered[questionIndex]) {
            return false;
        }
        answered[questionIndex] = true;
        correct[questionIndex] = correctAnswer;
        if (correctAnswer) {
            correctCount++;
            if (member) {
                pointsEarned += questions[questionIndex].points();
            }
        }
        return true;
    }

    /** True when this question was already answered. */
    public boolean isAnswered(int questionIndex) {
        return questionIndex >= 0 && questionIndex < questionCount
                && answered[questionIndex];
    }

    /**
     * The questions this student got WRONG (or skipped), as a fresh
     * exact-size array. Called when the quiz finishes, before the
     * session is removed, so the results page can offer a revision
     * quiz on exactly these questions.
     */
    public Question[] wrongQuestions() {
        int wrongCount = 0;
        for (int i = 0; i < questionCount; i++) {
            if (answered[i] && !correct[i]) {
                wrongCount++;
            }
        }
        Question[] wrong = new Question[wrongCount];
        int index = 0;
        for (int i = 0; i < questionCount; i++) {
            if (answered[i] && !correct[i]) {
                wrong[index] = questions[i];
                index++;
            }
        }
        return wrong;
    }

    /** True when every question has been answered. */
    public boolean allAnswered() {
        for (int i = 0; i < questionCount; i++) {
            if (!answered[i]) {
                return false;
            }
        }
        return true;
    }
}
