package studyquiz.manager;

import studyquiz.model.FlaggedQuestion;
import studyquiz.util.FileStore;

/**
 * FlagManager.java
 * Stores the questions students flagged for later review in ONE plain
 * Java array with a separate counter (assignment rule: no collections
 * for application objects). Flags are loaded from data/flags.txt at
 * startup and saved after every change.
 *
 * File format (data/flags.txt), one flag per line:
 *   flagId|userId|questionId|topic|difficulty|questionText|correctAnswer|flaggedAt
 */
public class FlagManager {

    private static final int MAX_FLAGS = 2000;

    /** Flag array + counter (STRICT assignment rule). */
    private FlaggedQuestion[] flags;
    private int flagCount;

    public FlagManager() {
        this.flags = new FlaggedQuestion[MAX_FLAGS];
        this.flagCount = 0;
        load();
    }

    /** Load flags.txt into the array at startup. */
    private void load() {
        String[] lines = FileStore.readLines("flags.txt");
        for (int i = 0; i < lines.length && flagCount < MAX_FLAGS; i++) {
            FlaggedQuestion flag = FlaggedQuestion.fromLine(lines[i]);
            if (flag != null) {
                flags[flagCount] = flag;
                flagCount++;
            }
        }
    }

    /** Save the whole array back to flags.txt. */
    private void save() {
        String[] lines = new String[flagCount];
        for (int i = 0; i < flagCount; i++) {
            lines[i] = flags[i].toLine();
        }
        FileStore.writeLines("flags.txt", lines);
    }

    /**
     * Add one flag. Returns false when this user already flagged this
     * question (same questionId), so a question is only in the review
     * list once.
     */
    public boolean add(FlaggedQuestion flag) {
        if (flag == null || flagCount >= MAX_FLAGS) {
            return false;
        }
        for (int i = 0; i < flagCount; i++) {
            if (flags[i].getUserId().equals(flag.getUserId())
                    && flags[i].getQuestionId().equals(flag.getQuestionId())) {
                return false;
            }
        }
        flags[flagCount] = flag;
        flagCount++;
        save();
        return true;
    }

    /** All flags of one user, newest first (loop + array copy). */
    public FlaggedQuestion[] flagsOf(String userId) {
        int count = 0;
        for (int i = 0; i < flagCount; i++) {
            if (flags[i].getUserId().equals(userId)) {
                count++;
            }
        }
        FlaggedQuestion[] result = new FlaggedQuestion[count];
        int index = 0;
        // newest first: walk backwards over the array
        for (int i = flagCount - 1; i >= 0; i--) {
            if (flags[i].getUserId().equals(userId)) {
                result[index] = flags[i];
                index++;
            }
        }
        return result;
    }

    /**
     * Remove one reviewed flag (loop-based delete: shift everything
     * after it one slot left). Only the owner can remove their flag.
     */
    public boolean remove(String userId, String flagId) {
        for (int i = 0; i < flagCount; i++) {
            if (flags[i].getFlagId().equals(flagId)
                    && flags[i].getUserId().equals(userId)) {
                for (int j = i + 1; j < flagCount; j++) {
                    flags[j - 1] = flags[j];
                }
                flags[flagCount - 1] = null;
                flagCount--;
                save();
                return true;
            }
        }
        return false;
    }

    /** Total flags stored (for reports). */
    public int totalFlags() {
        return flagCount;
    }
}
