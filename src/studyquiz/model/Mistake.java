package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * Mistake.java
 * One question a student answered wrongly during a quiz, stored
 * automatically in the AI Mistake Notebook (data/mistakes.txt).
 *
 * File format (one mistake per line, |-separated):
 *   mistakeId|userId|topic|difficulty|questionText|studentAnswer|correctAnswer|explanation|status|recordedAt
 */
public class Mistake {

    public static final String STATUS_UNRESOLVED = "UNRESOLVED";
    public static final String STATUS_RESOLVED = "RESOLVED";

    private final String mistakeId;
    private final String userId;
    private final String topic;
    private final String difficulty;
    private final String questionText;
    private final String studentAnswer;
    private final String correctAnswer;
    private final String explanation;
    private final String status;
    private final String recordedAt;

    public Mistake(String mistakeId, String userId, String topic, String difficulty,
                   String questionText, String studentAnswer, String correctAnswer,
                   String explanation, String status, String recordedAt) {
        this.mistakeId = mistakeId;
        this.userId = userId;
        this.topic = topic;
        this.difficulty = difficulty;
        this.questionText = questionText;
        this.studentAnswer = studentAnswer;
        this.correctAnswer = correctAnswer;
        this.explanation = explanation;
        this.status = STATUS_RESOLVED.equals(status) ? STATUS_RESOLVED : STATUS_UNRESOLVED;
        this.recordedAt = recordedAt;
    }

    public String getMistakeId() { return mistakeId; }
    public String getUserId() { return userId; }
    public String getTopic() { return topic; }
    public String getDifficulty() { return difficulty; }
    public String getQuestionText() { return questionText; }
    public String getStudentAnswer() { return studentAnswer; }
    public String getCorrectAnswer() { return correctAnswer; }
    public String getExplanation() { return explanation; }
    public String getStatus() { return status; }
    public String getRecordedAt() { return recordedAt; }

    public boolean isResolved() {
        return STATUS_RESOLVED.equals(status);
    }

    /** Return a copy of this mistake with an updated status (RESOLVED or UNRESOLVED). */
    public Mistake withStatus(String newStatus) {
        return new Mistake(mistakeId, userId, topic, difficulty, questionText,
                studentAnswer, correctAnswer, explanation, newStatus, recordedAt);
    }

    /** Return a copy reassigned to a member account when a guest registers/logs in. */
    public Mistake withUserId(String newUserId) {
        return new Mistake(mistakeId, newUserId, topic, difficulty, questionText,
                studentAnswer, correctAnswer, explanation, status, recordedAt);
    }

    /** Format as one |-separated line for data/mistakes.txt. */
    public String toLine() {
        return mistakeId + "|" + userId + "|"
                + FileStore.saveValue(topic) + "|"
                + FileStore.saveValue(difficulty) + "|"
                + FileStore.saveValue(questionText) + "|"
                + FileStore.saveValue(studentAnswer) + "|"
                + FileStore.saveValue(correctAnswer) + "|"
                + FileStore.saveValue(explanation) + "|"
                + status + "|"
                + recordedAt;
    }

    /** Parse one line from data/mistakes.txt, or null if malformed. */
    public static Mistake fromLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return null;
        }
        String[] parts = line.split("\\|", -1);
        if (parts.length < 10) {
            return null;
        }
        return new Mistake(
                parts[0].trim(),
                parts[1].trim(),
                FileStore.loadValue(parts[2]),
                FileStore.loadValue(parts[3]),
                FileStore.loadValue(parts[4]),
                FileStore.loadValue(parts[5]),
                FileStore.loadValue(parts[6]),
                FileStore.loadValue(parts[7]),
                parts[8].trim(),
                parts[9].trim()
        );
    }
}
