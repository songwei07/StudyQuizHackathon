package studyquiz.manager;

import studyquiz.model.Mistake;
import studyquiz.util.FileStore;

/**
 * MistakeManager.java
 * Stores every student's AI Mistake Notebook entries in ONE plain Java array
 * with a separate counter (STRICT assignment rule: no Java collections).
 * Loaded from data/mistakes.txt at startup and saved immediately on change.
 *
 * File format (data/mistakes.txt):
 *   mistakeId|userId|topic|difficulty|questionText|studentAnswer|correctAnswer|explanation|status|recordedAt
 */
public class MistakeManager {

    private static final int MAX_MISTAKES = 3000;

    /** Mistake array + counter (STRICT assignment rule). */
    private Mistake[] mistakes;
    private int mistakeCount;

    public MistakeManager() {
        this.mistakes = new Mistake[MAX_MISTAKES];
        this.mistakeCount = 0;
        load();
    }

    /** Load data/mistakes.txt into the array at startup. */
    private void load() {
        String[] lines = FileStore.readLines("mistakes.txt");
        for (int i = 0; i < lines.length && mistakeCount < MAX_MISTAKES; i++) {
            Mistake item = Mistake.fromLine(lines[i]);
            if (item != null) {
                mistakes[mistakeCount] = item;
                mistakeCount++;
            }
        }
    }

    /** Save the entire array back to data/mistakes.txt. */
    private void save() {
        String[] lines = new String[mistakeCount];
        for (int i = 0; i < mistakeCount; i++) {
            lines[i] = mistakes[i].toLine();
        }
        FileStore.writeLines("mistakes.txt", lines);
    }

    /**
     * Record a newly missed question. If the exact same question text was
     * already recorded for this user, update it back to UNRESOLVED with the
     * latest answer and explanation instead of creating duplicates.
     */
    public synchronized Mistake record(String userId, String topic, String difficulty,
                                       String questionText, String studentAnswer,
                                       String correctAnswer, String explanation) {
        if (userId == null || userId.trim().isEmpty() || questionText == null || questionText.trim().isEmpty()) {
            return null;
        }
        String cleanAnswer = (studentAnswer == null || studentAnswer.trim().isEmpty())
                ? "(no answer)" : studentAnswer.trim();
        String stamp = FileStore.timestamp();

        // Update existing entry if this user missed the same question again.
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getUserId().equals(userId)
                    && mistakes[i].getQuestionText().equalsIgnoreCase(questionText.trim())) {
                Mistake updated = new Mistake(
                        mistakes[i].getMistakeId(), userId, topic, difficulty,
                        questionText.trim(), cleanAnswer, correctAnswer,
                        explanation, Mistake.STATUS_UNRESOLVED, stamp);
                mistakes[i] = updated;
                save();
                return updated;
            }
        }

        // Array full? Evict the oldest resolved entry (or oldest entry overall).
        if (mistakeCount >= MAX_MISTAKES) {
            int evict = 0;
            for (int i = 0; i < mistakeCount; i++) {
                if (mistakes[i].isResolved()) {
                    evict = i;
                    break;
                }
            }
            for (int j = evict + 1; j < mistakeCount; j++) {
                mistakes[j - 1] = mistakes[j];
            }
            mistakes[mistakeCount - 1] = null;
            mistakeCount--;
        }

        String id = "MK" + System.currentTimeMillis() % 100000000;
        while (findById(id) != null) {
            id = id + "0";
        }
        Mistake created = new Mistake(id, userId, topic, difficulty, questionText.trim(),
                cleanAnswer, correctAnswer, explanation, Mistake.STATUS_UNRESOLVED, stamp);
        mistakes[mistakeCount] = created;
        mistakeCount++;
        save();
        return created;
    }

    /** Find one mistake by id (loop search). */
    public synchronized Mistake findById(String mistakeId) {
        if (mistakeId == null) {
            return null;
        }
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getMistakeId().equals(mistakeId)) {
                return mistakes[i];
            }
        }
        return null;
    }

    /**
     * All mistakes of one user (newest first), optionally filtered by topic
     * and whether resolved items should be included.
     */
    public synchronized Mistake[] mistakesOf(String userId, String topicFilter, boolean includeResolved) {
        if (userId == null) {
            return new Mistake[0];
        }
        String filter = topicFilter == null ? "" : topicFilter.trim();
        int count = 0;
        for (int i = 0; i < mistakeCount; i++) {
            if (matches(mistakes[i], userId, filter, includeResolved)) {
                count++;
            }
        }
        Mistake[] result = new Mistake[count];
        int index = 0;
        for (int i = mistakeCount - 1; i >= 0; i--) {
            if (matches(mistakes[i], userId, filter, includeResolved)) {
                result[index] = mistakes[i];
                index++;
            }
        }
        return result;
    }

    private boolean matches(Mistake item, String userId, String topicFilter, boolean includeResolved) {
        if (!item.getUserId().equals(userId)) {
            return false;
        }
        if (!includeResolved && item.isResolved()) {
            return false;
        }
        if (!topicFilter.isEmpty() && !item.getTopic().equalsIgnoreCase(topicFilter)) {
            return false;
        }
        return true;
    }

    /** Count unresolved mistakes for a user overall. */
    public synchronized int unresolvedCount(String userId) {
        int count = 0;
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getUserId().equals(userId) && !mistakes[i].isResolved()) {
                count++;
            }
        }
        return count;
    }

    /** Count unresolved mistakes for a user on one specific topic. */
    public synchronized int unresolvedCountForTopic(String userId, String topic) {
        if (userId == null || topic == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getUserId().equals(userId)
                    && !mistakes[i].isResolved()
                    && mistakes[i].getTopic().equalsIgnoreCase(topic)) {
                count++;
            }
        }
        return count;
    }

    /** Mark a mistake as RESOLVED (mastered) or UNRESOLVED (update loop). */
    public synchronized boolean setResolved(String userId, String mistakeId, boolean resolved) {
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getMistakeId().equals(mistakeId)
                    && mistakes[i].getUserId().equals(userId)) {
                mistakes[i] = mistakes[i].withStatus(
                        resolved ? Mistake.STATUS_RESOLVED : Mistake.STATUS_UNRESOLVED);
                save();
                return true;
            }
        }
        return false;
    }

    /** Delete one mistake owned by this user (loop shift). */
    public synchronized boolean delete(String userId, String mistakeId) {
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getMistakeId().equals(mistakeId)
                    && mistakes[i].getUserId().equals(userId)) {
                for (int j = i + 1; j < mistakeCount; j++) {
                    mistakes[j - 1] = mistakes[j];
                }
                mistakes[mistakeCount - 1] = null;
                mistakeCount--;
                save();
                return true;
            }
        }
        return false;
    }

    /** Re-attach a guest's mistakes to a member account upon signup/login. */
    public synchronized int reassignMistakes(String guestId, String memberId) {
        if (guestId == null || guestId.isEmpty() || memberId == null || memberId.isEmpty()) {
            return 0;
        }
        int moved = 0;
        for (int i = 0; i < mistakeCount; i++) {
            if (mistakes[i].getUserId().equals(guestId)) {
                mistakes[i] = mistakes[i].withUserId(memberId);
                moved++;
            }
        }
        if (moved > 0) {
            save();
        }
        return moved;
    }
}
