package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * MCQQuestion.java
 * Multiple-choice question: several options, exactly one correct one.
 * Options are stored as two parallel arrays (option ids and option texts)
 * with one counter, per the assignment's plain-array rule.
 */
public class MCQQuestion extends Question {

    /** Option letters, e.g. "A", "B", "C", "D". */
    private final String[] optionIds;

    /** Option texts, same order and length as optionIds. */
    private final String[] optionTexts;

    /** How many options this question has. */
    private final int optionCount;

    /** The letter of the correct option, e.g. "B". */
    private final String answerLetter;

    /**
     * Create an MCQ question.
     * rawOptions is a semicolon-separated list of option texts; when no
     * answerLetter is given the FIRST option is the correct one (the AI
     * format) and the options are shuffled so the correct answer lands
     * on a random letter instead of always A.
     */
    public MCQQuestion(String id, String topic, String difficulty, String text,
                       String explanation, String rawOptions, String answerLetter) {
        super(id, topic, difficulty, text, explanation);
        String[] parts = rawOptions.split(";");
        int count = Math.min(parts.length, 5);
        this.optionIds = new String[count];
        this.optionTexts = new String[count];
        for (int i = 0; i < count; i++) {
            this.optionIds[i] = "ABCDE".substring(i, i + 1);
            this.optionTexts[i] = parts[i].trim();
        }
        this.optionCount = count;

        if (answerLetter != null && !answerLetter.trim().isEmpty()) {
            // Explicit letter (a saved bank question): options keep their
            // stored order so the letter stays meaningful.
            this.answerLetter = answerLetter.trim().toUpperCase();
        } else {
            // AI format: option 1 is correct. Shuffle ONLY the texts;
            // the letters stay fixed to their positions (A = position 0,
            // B = position 1, ...). Track where the correct text lands
            // and take that position's letter as the answer.
            int correctIndex = 0;
            for (int i = count - 1; i > 0; i--) {
                int j = RANDOM.nextInt(i + 1);
                String tempText = optionTexts[i];
                optionTexts[i] = optionTexts[j];
                optionTexts[j] = tempText;
                if (correctIndex == i) {
                    correctIndex = j;
                } else if (correctIndex == j) {
                    correctIndex = i;
                }
            }
            this.answerLetter = optionIds[correctIndex];
        }
    }

    /** Shared shuffler for the option display order (never used for scoring). */
    private static final java.util.Random RANDOM = new java.util.Random();

    public int getOptionCount() {
        return optionCount;
    }

    public String getOptionId(int index) {
        return optionIds[index];
    }

    public String getOptionText(int index) {
        return optionTexts[index];
    }

    @Override
    public String getType() {
        return "MCQ";
    }

    @Override
    public String getInstructions() {
        return "Choose the one correct answer.";
    }

    @Override
    public boolean isCorrect(String answer) {
        if (answer == null) {
            return false;
        }
        return answerLetter.equals(answer.trim().toUpperCase());
    }

    @Override
    public String correctAnswerText() {
        for (int i = 0; i < optionCount; i++) {
            if (optionIds[i].equals(answerLetter)) {
                return answerLetter + ". " + optionTexts[i];
            }
        }
        return answerLetter;
    }

    @Override
    public String correctOptionId() {
        return answerLetter;
    }

    @Override
    public String toLine() {
        StringBuilder options = new StringBuilder();
        for (int i = 0; i < optionCount; i++) {
            if (i > 0) {
                options.append(";");
            }
            options.append(FileStore.saveValue(optionTexts[i]));
        }
        return "MCQ|" + FileStore.saveValue(id) + "|" + FileStore.saveValue(topic) + "|"
                + difficulty + "|" + FileStore.saveValue(text)
                + "|" + FileStore.saveValue(explanation) + "|" + options + "|" + answerLetter;
    }
}
