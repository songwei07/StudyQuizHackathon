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
     * rawOptions is a comma-separated list of option texts; the first
     * one must be the CORRECT one (the quiz shuffles for the student).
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
        // Default answer: first option (A). Used when the AI lists options
        // with the correct one first; an explicit letter overrides it.
        if (answerLetter != null && !answerLetter.trim().isEmpty()) {
            this.answerLetter = answerLetter.trim().toUpperCase();
        } else {
            this.answerLetter = "A";
        }
    }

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
