package studyquiz.model;

/**
 * FlaggedQuestion.java
 * One quiz question the student flagged for later review. The question
 * text and the CORRECT ANSWER are copied into the flag when it is made,
 * so the review still works after the quiz session is gone. The correct
 * answer is stored only here - it is never sent to the browser before
 * the answer is checked.
 *
 * File format (data/flags.txt), one flag per line:
 *   flagId|userId|questionId|topic|difficulty|questionText|correctAnswer|flaggedAt
 */
public class FlaggedQuestion {

    private final String flagId;
    private final String userId;
    private final String questionId;
    private final String topic;
    private final String difficulty;
    private final String questionText;
    private final String correctAnswer;
    private final String flaggedAt;

    public FlaggedQuestion(String flagId, String userId, String questionId, String topic,
                           String difficulty, String questionText, String correctAnswer,
                           String flaggedAt) {
        this.flagId = flagId;
        this.userId = userId;
        this.questionId = questionId;
        this.topic = topic;
        this.difficulty = difficulty;
        this.questionText = questionText;
        this.correctAnswer = correctAnswer;
        this.flaggedAt = flaggedAt;
    }

    public String getFlagId() { return flagId; }
    public String getUserId() { return userId; }
    public String getQuestionId() { return questionId; }
    public String getTopic() { return topic; }
    public String getDifficulty() { return difficulty; }
    public String getQuestionText() { return questionText; }
    public String getCorrectAnswer() { return correctAnswer; }
    public String getFlaggedAt() { return flaggedAt; }

    /** One line for flags.txt (pipe-separated, safe via FileStore.record). */
    public String toLine() {
        return studyquiz.util.FileStore.record(flagId, userId, questionId, topic,
                difficulty, questionText, correctAnswer, flaggedAt);
    }

    /** Rebuild a flag from one line of flags.txt. */
    public static FlaggedQuestion fromLine(String line) {
        String[] f = line.split("\\|");
        if (f.length < 8) {
            return null;
        }
        return new FlaggedQuestion(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7]);
    }
}
