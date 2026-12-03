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
    public synchronized void addAttempt(Attempt attempt) {
        if (attempt != null && attemptCount < MAX_ATTEMPTS) {
            attempts[attemptCount] = attempt;
            attemptCount++;
            save();
        }
    }

    /** Attempts of one user (NEWEST FIRST), as a fresh exact-size array. */
    public synchronized Attempt[] attemptsOf(String userId) {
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

    /** Total points earned by one user (leaderboard input, all time). */
    public synchronized int pointsOf(String userId) {
        return pointsOf(userId, "all");
    }

    /** Total points earned by one user in a given period ("daily", "weekly", or "all"). */
    public synchronized int pointsOf(String userId, String period) {
        if (userId == null) {
            return 0;
        }
        String today = FileStore.today();
        String weekStart = java.time.LocalDate.now().minusDays(6).toString();
        int total = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)
                    && inPeriod(attempts[i].getTimestamp(), period, today, weekStart)) {
                total += attempts[i].getPointsEarned();
            }
        }
        return total;
    }

    /** True when a timestamp string falls inside the requested period. */
    private boolean inPeriod(String timestamp, String period, String today, String weekStart) {
        if (period == null || period.isEmpty() || "all".equals(period)) {
            return true;
        }
        if (timestamp == null || timestamp.length() < 10) {
            return false;
        }
        String day = timestamp.substring(0, 10);
        if ("daily".equals(period)) {
            return day.equals(today);
        }
        if ("weekly".equals(period)) {
            return day.compareTo(weekStart) >= 0 && day.compareTo(today) <= 0;
        }
        return true;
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
    public synchronized int reassignAttempts(String guestId, String memberId) {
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
     * Leaderboard with a time filter: "all" (default), "daily" (attempts
     * of today only) or "weekly" (last 7 days). Members sorted by points
     * (desc), then quizzes (desc). Selection sort on a copy.
     */
    public synchronized String[][] leaderboard(UserManager userManager, int limit, String period) {
        User[] members = userManager.allMembers();
        int memberTotal = members.length;
        String[][] rows = new String[memberTotal][];
        String today = FileStore.today();
        String weekStart = java.time.LocalDate.now().minusDays(6).toString();
        for (int i = 0; i < memberTotal; i++) {
            String id = members[i].getUserId();
            int points = 0;
            int quizzes = 0;
            for (int j = 0; j < attemptCount; j++) {
                if (attempts[j].getUserId().equals(id)
                        && inPeriod(attempts[j].getTimestamp(), period, today, weekStart)) {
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

    /** Backwards-compatible overload: leaderboard over all time. */
    public String[][] leaderboard(UserManager userManager, int limit) {
        return leaderboard(userManager, limit, "all");
    }

    /**
     * Knowledge Gap Tracker: compute mastery for every topic this user has
     * attempted, paired with unresolved mistakes from MistakeManager.
     * Each row is [topic, accuracyPercent, masteryBand, totalQuestions, unresolvedMistakes],
     * sorted ascending by accuracy (weakest topics first). Plain arrays only.
     */
    public synchronized String[][] topicMastery(String userId, MistakeManager mistakes) {
        Attempt[] history = attemptsOf(userId);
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
            String band = masteryBandOf(accuracy);
            int unresolved = mistakes == null ? 0
                    : mistakes.unresolvedCountForTopic(userId, names[i]);
            rows[i] = new String[] {
                    names[i],
                    String.valueOf(accuracy),
                    band,
                    String.valueOf(totals[i]),
                    String.valueOf(unresolved)
            };
        }

        // Selection sort ascending by accuracy (weakest first), then unresolved mistakes desc
        for (int i = 0; i < distinct - 1; i++) {
            int pick = i;
            for (int j = i + 1; j < distinct; j++) {
                double aj = Double.parseDouble(rows[j][1]);
                double ap = Double.parseDouble(rows[pick][1]);
                int mj = Integer.parseInt(rows[j][4]);
                int mp = Integer.parseInt(rows[pick][4]);
                if (aj < ap || (aj == ap && mj > mp)) {
                    pick = j;
                }
            }
            if (pick != i) {
                String[] temp = rows[i];
                rows[i] = rows[pick];
                rows[pick] = temp;
            }
        }
        return rows;
    }

    /** Human-readable mastery band for a percentage score. */
    public static String masteryBandOf(double accuracy) {
        if (accuracy >= 80) { return "Strong"; }
        if (accuracy >= 65) { return "Good"; }
        if (accuracy >= 50) { return "Average"; }
        return "Needs improvement";
    }

    /**
     * Learning streak (LeetCode-style): how many days in a row this user
     * has finished at least one quiz. Counting starts from today, or from
     * yesterday when today has no quiz yet, so a streak is not lost the
     * moment the day begins. Java LocalDate does the calendar math.
     */
    public int streakOf(String userId) {
        // Collect distinct active days (yyyy-MM-dd), oldest first.
        String[] days = new String[attemptCount];
        int dayCount = 0;
        for (int i = 0; i < attemptCount; i++) {
            if (attempts[i].getUserId().equals(userId)) {
                String day = attempts[i].getTimestamp().substring(0, 10);
                boolean seen = false;
                for (int j = 0; j < dayCount; j++) {
                    if (days[j].equals(day)) {
                        seen = true;
                        break;
                    }
                }
                if (!seen) {
                    days[dayCount] = day;
                    dayCount++;
                }
            }
        }
        if (dayCount == 0) {
            return 0;
        }
        java.time.LocalDate cursor = java.time.LocalDate.now();
        if (!dayListed(days, dayCount, cursor.toString())) {
            cursor = cursor.minusDays(1);
            if (!dayListed(days, dayCount, cursor.toString())) {
                return 0;
            }
        }
        int streak = 0;
        while (dayListed(days, dayCount, cursor.toString())) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    /** True when the day array contains this date string. */
    private boolean dayListed(String[] days, int dayCount, String day) {
        for (int i = 0; i < dayCount; i++) {
            if (days[i].equals(day)) {
                return true;
            }
        }
        return false;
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
