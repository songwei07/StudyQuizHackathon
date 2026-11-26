package studyquiz.manager;


import studyquiz.model.Attempt;
import studyquiz.model.User;
import studyquiz.util.FileStore;

/**
 * ProgressManager.java
 * Every finished quiz becomes an Attempt stored in a plain array with a
 * counter. This class computes all statistics (dashboard, progress page,
 * leaderboard) from that array and writes the progress report file.
 *
 * File format (data/attempts.txt), one attempt per line:
 *   timestamp|userId|topic|difficulty|mode|correct|total|secondsTaken|pointsEarned
 */
public class ProgressManager {

    private static final int MAX_ATTEMPTS = 5000;

    /** Attempt array + counter (STRICT assignment rule). */
    private Attempt[] attempts;
    private int attemptCount;

    public ProgressManager() {
        this.attempts = new Attempt[MAX_ATTEMPTS];
        this.attemptCount = 0;
        load();
    }

    private void load() {
        String[] lines = FileStore.readLines("attempts.txt");
        for (int i = 0; i < lines.length && attemptCount < MAX_ATTEMPTS; i++) {
            Attempt attempt = Attempt.fromLine(lines[i]);
            if (attempt != null) {
                attempts[attemptCount] = attempt;
                attemptCount++;
            }
        }
    }

    private void save() {
        String[] lines = new String[attemptCount];
        for (int i = 0; i < attemptCount; i++) {
            lines[i] = attempts[i].toLine();
        }
        FileStore.writeLines("attempts.txt", lines);
    }

    /** Add one finished quiz to the history. */
    public void addAttempt(Attempt attempt) {
        if (attempt != null && attemptCount < MAX_ATTEMPTS) {
            attempts[attemptCount] = attempt;
            attemptCount++;
            save();
        }
    }

    /** Attempts of one user (NEWEST FIRST), as a fresh exact-size array. */
    public Attempt[] attemptsOf(String userId) {
        int count = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                count++;
            }
        }
        Attempt[] result = new Attempt[count];
        int index = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                result[index] = attempts[i];
                index++;
            }
        }
        // newest first: reverse the copy
        for (int i = 0; i < count / 2; i++) {
            Attempt temp = result[i];
            result[i] = result[count - 1 - i];
            result[count - 1 - i] = temp;
        }
        return result;
    }

    /** Total quizzes finished by one user. */
    public int quizCount(String userId) {
        int count = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                count++;
            }
        }
        return count;
    }

    /** Total questions answered by one user. */
    public int questionsAnswered(String userId) {
        int count = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                count += attempts[i].getTotal();
            }
        }
        return count;
    }

    /** Total correct answers of one user. */
    public int correctCount(String userId) {
        int count = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                count += attempts[i].getCorrect();
            }
        }
        return count;
    }

    /** Total study seconds of one user. */
    public int studySeconds(String userId) {
        int total = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                total += attempts[i].getSecondsTaken();
            }
        }
        return total;
    }

    /** Total points earned by one user (leaderboard input). */
    public int pointsOf(String userId) {
        int total = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                total += attempts[i].getPointsEarned();
            }
        }
        return total;
    }

    /** Accuracy percent for one user (0 when no questions yet). */
    public double accuracy(String userId) {
        int answered = 0;
        int correct = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                answered += attempts[i].getTotal();
                correct += attempts[i].getCorrect();
            }
        }
        if (answered == 0) {
            return 0;
        }
        return Math.round((correct * 1000.0) / answered) / 10.0;
    }

    /**
     * Re-attach a guest's attempts to a new member account
     * (called when a guest signs up or logs in with a guestId).
     */
    public int reassignAttempts(String guestId, String memberId) {
        int moved = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(guestId)) {
                attempts[i] = reassign(attempts[i], memberId);
                moved++;
            }
        }
        if (moved > 0) {
            save();
        }
        return moved;
    }

    /** Copy of an attempt with a different user id (update operation). */
    private Attempt reassign(Attempt original, String newUserId) {
        return new Attempt(original.getTimestamp(), newUserId, original.getTopic(),
                original.getDifficulty(), original.getMode(), original.getCorrect(),
                original.getTotal(), original.getSecondsTaken(),
                original.getPointsEarned());
    }

    /**
     * Leaderboard: all members sorted by points (desc), then quizzes (desc).
     * Selection sort on a copy - simple and adequate for a class project.
     */
    public String[][] leaderboard(UserManager userManager, int limit) {
        // Gather all members and their points/quiz totals from the attempts.
        User[] members = userManager.allMembers();
        int memberTotal = members.length;
        String[][] rows = new String[memberTotal][];
        for (int i = 0; i < memberTotal; i++) {
            String id = members[i].getUserId();
            int points = 0;
            int quizzes = 0;
            for (int j = 0; j < attemptCount; j++) {
                if (attempts[j].getUserId().equals(id)) {
                    points += attempts[j].getPointsEarned();
                    quizzes++;
                }
            }
            rows[i] = new String[] {
                    members[i].getDisplayName(),
                    String.valueOf(points),
                    String.valueOf(quizzes)
            };
        }
        // selection sort by points desc, then quizzes desc
        for (int i = 0; i < memberTotal - 1; i++) {
            int best = i;
            for (int j = i + 1; j < memberTotal; j++) {
                int pj = Integer.parseInt(rows[j][1]);
                int qb = Integer.parseInt(rows[best][1]);
                if (pj > qb || (pj == qb && Integer.parseInt(rows[j][2]) > Integer.parseInt(rows[best][2]))) {
                    best = j;
                }
            }
            if (best != i) {
                String[] temp = rows[i];
                rows[i] = rows[best];
                rows[best] = temp;
            }
        }
        int size = Math.min(limit, memberTotal);
        String[][] top = new String[size][];
        for (int i = 0; i < size; i++) {
            top[i] = new String[] {
                    String.valueOf(i + 1), rows[i][0], rows[i][1], rows[i][2]
            };
        }
        return top;
    }

    /**
     * Write the progress report of one user into a generated .txt file
     * (assignment rule: reports must be saved to text files).
     * Throws DataFileException when the report file cannot be written.
     */
    public String writeReport(String userId, String displayName)
            throws studyquiz.exceptions.DataFileException {
        StringBuilder report = new StringBuilder();
        report.append("STUDYQUIZ PROGRESS REPORT\n");
        report.append("Generated: ").append(FileStore.timestamp()).append("\n");
        report.append("Student: ").append(displayName).append("\n\n");
        report.append("Quizzes taken: ").append(quizCount(userId)).append("\n");
        report.append("Questions answered: ").append(questionsAnswered(userId)).append("\n");
        report.append("Correct answers: ").append(correctCount(userId)).append("\n");
        report.append("Accuracy: ").append(accuracy(userId)).append("%\n");
        report.append("Study time: ").append(studySeconds(userId) / 60).append(" minutes\n\n");
        report.append("QUIZ HISTORY (newest first)\n");
        report.append("--------------------------\n");
        Attempt[] history = attemptsOf(userId);
        if (history.length == 0) {
            report.append("No quizzes taken yet.\n");
        } else {
            for (int i = 0; i < history.length; i++) {
                Attempt a = history[i];
                report.append(a.getTimestamp()).append("  ")
                        .append(a.getTopic()).append("  ")
                        .append(a.getDifficulty()).append("  ")
                        .append(a.getCorrect()).append("/").append(a.getTotal())
                        .append(" (").append(a.accuracy()).append("%)\n");
            }
        }
        String fileName = "progress_report_" + userId + ".txt";
        FileStore.writeText(fileName, report.toString());
        return fileName;
    }}
