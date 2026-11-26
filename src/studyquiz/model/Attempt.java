package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * Attempt.java
 * One finished quiz, saved to the history file. Progress and dashboard
 * statistics are computed from the list of attempts.
 */
public class Attempt {

    private final String timestamp;
    private final String userId;
    private final String topic;
    private final String difficulty;
    private final String mode;        // "TIMED" or "UNTIMED"
    private final int correct;
    private final int total;
    private final int secondsTaken;
    private final int pointsEarned;

    public Attempt(String timestamp, String userId, String topic, String difficulty,
                   String mode, int correct, int total, int secondsTaken, int pointsEarned) {
        this.timestamp = timestamp;
        this.userId = userId;
        this.topic = topic;
        this.difficulty = difficulty;
        this.mode = mode;
        this.correct = correct;
        this.total = total;
        this.secondsTaken = secondsTaken;
        this.pointsEarned = pointsEarned;
    }

    public String getTimestamp() { return timestamp; }
    public String getUserId() { return userId; }
    public String getTopic() { return topic; }
    public String getDifficulty() { return difficulty; }
    public String getMode() { return mode; }
    public int getCorrect() { return correct; }
    public int getTotal() { return total; }
    public int getSecondsTaken() { return secondsTaken; }
    public int getPointsEarned() { return pointsEarned; }

    /** Accuracy as a percentage 0-100 (rounded to one decimal). */
    public double accuracy() {
        if (total <= 0) {
            return 0;
        }
        return Math.round((correct * 1000.0) / total) / 10.0;
    }

    /** One line for attempts.txt (topic is escaped, numbers are safe). */
    public String toLine() {
        return timestamp + "|" + FileStore.saveValue(userId) + "|" + FileStore.saveValue(topic)
                + "|" + difficulty + "|" + mode + "|" + correct + "|" + total + "|"
                + secondsTaken + "|" + pointsEarned;
    }

    /** Rebuild an attempt from one line of attempts.txt (unescaping saved values). */
    public static Attempt fromLine(String line) {
        String[] f = line.split("\\|");
        if (f.length < 9) {
            return null;
        }
        try {
            return new Attempt(f[0], FileStore.loadValue(f[1]), FileStore.loadValue(f[2]),
                    f[3], f[4],
                    Integer.parseInt(f[5].trim()),
                    Integer.parseInt(f[6].trim()),
                    Integer.parseInt(f[7].trim()),
                    Integer.parseInt(f[8].trim()));
        } catch (NumberFormatException error) {
            return null;
        }
    }
}
