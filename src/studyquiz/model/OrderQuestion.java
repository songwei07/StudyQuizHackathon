package studyquiz.model;

import java.util.Random;

import studyquiz.util.FileStore;

/**
 * OrderQuestion.java
 * Ordering question: the student arranges items into the correct sequence.
 * Items are stored in the CORRECT order in a plain array; a shuffled copy
 * is given to the student, and their arrangement is compared to the
 * original order.
 */
public class OrderQuestion extends Question {

    /** The items in their CORRECT order. */
    private final String[] items;

    /** How many items this question has. */
    private final int itemCount;

    /** Shared shuffler (used only to display options, never to score). */
    private static final Random RANDOM = new Random();

    /**
     * Create an ordering question.
     * rawItems is a semicolon-separated list in the CORRECT order.
     */
    public OrderQuestion(String id, String topic, String difficulty, String text,
                         String explanation, String rawItems) {
        super(id, topic, difficulty, text, explanation);
        String[] parts = rawItems.split(";");
        int count = Math.min(parts.length, 8);
        this.items = new String[count];
        for (int i = 0; i < count; i++) {
            this.items[i] = parts[i].trim();
        }
        this.itemCount = count;
    }

    public int getItemCount() {
        return itemCount;
    }

    public String getItem(int index) {
        return items[index];
    }

    @Override
    public String getType() {
        return "ORDER";
    }

    @Override
    public String getInstructions() {
        return "Drag the items (or use the arrow buttons) into the correct order.";
    }

    @Override
    public boolean isCorrect(String answer) {
        if (answer == null) {
            return false;
        }
        // The student's answer is ids "1..n" joined by commas, where id "1"
        // is the first item of the ORIGINAL (correct) order.
        String[] givenOrder = answer.split(",");
        if (givenOrder.length != itemCount) {
            return false;
        }
        for (int i = 0; i < itemCount; i++) {
            if (!String.valueOf(i + 1).equals(givenOrder[i].trim())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String correctAnswerText() {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < itemCount; i++) {
            if (i > 0) {
                all.append("  \u2192  ");
            }
            all.append(i + 1).append(". ").append(items[i]);
        }
        return all.toString();
    }

    /**
     * Return the items in a shuffled order for display. The original
     * positions (1..n) travel with the items as their ids, which is how
     * the frontend sends the student's arrangement back.
     */
    public String[] shuffledItemIds() {
        String[] ids = new String[itemCount];
        for (int i = 0; i < itemCount; i++) {
            ids[i] = String.valueOf(i + 1);
        }
        // Fisher-Yates shuffle; reshuffle while it accidentally equals the
        // correct order (a fully-solved ordering would be pointless).
        do {
            for (int i = itemCount - 1; i > 0; i--) {
                int j = RANDOM.nextInt(i + 1);
                String temp = ids[i];
                ids[i] = ids[j];
                ids[j] = temp;
            }
        } while (isCorrect(String.join(",", ids)));
        return ids;
    }

    @Override
    public String toLine() {
        StringBuilder raw = new StringBuilder();
        for (int i = 0; i < itemCount; i++) {
            if (i > 0) {
                raw.append(";");
            }
            raw.append(FileStore.saveValue(items[i]));
        }
        return "ORDER|" + FileStore.saveValue(id) + "|" + FileStore.saveValue(topic) + "|"
                + difficulty + "|" + FileStore.saveValue(text)
                + "|" + FileStore.saveValue(explanation) + "|" + raw;
    }
}
