package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * FIBQuestion.java
 * Fill-in-the-blank question: the student types the missing word or phrase.
 * Several accepted answers can be stored (parallel array + counter).
 */
public class FIBQuestion extends Question {

    /** All accepted answers, compared without case. */
    private final String[] accepted;

    /** How many accepted answers exist. */
    private final int acceptedCount;

    /**
     * Create a fill-in-the-blank question.
     * rawAnswers is a semicolon-separated list of accepted answers.
     */
    public FIBQuestion(String id, String topic, String difficulty, String text,
                       String explanation, String rawAnswers) {
        super(id, topic, difficulty, text, explanation);
        String[] parts = rawAnswers.split(";");
        int count = Math.min(parts.length, 6);
        this.accepted = new String[count];
        for (int i = 0; i < count; i++) {
            this.accepted[i] = parts[i].trim();
        }
        this.acceptedCount = count;
    }

    public int getAcceptedCount() {
        return acceptedCount;
    }

    public String getAccepted(int index) {
        return accepted[index];
    }

    @Override
    public String getType() {
        return "FIB";
    }

    @Override
    public String getInstructions() {
        return "Type the missing word, phrase or value.";
    }

    @Override
    public boolean isCorrect(String answer) {
        if (answer == null) {
            return false;
        }
        String given = answer.trim();
        if (given.isEmpty()) {
            return false;
        }
        for (int i = 0; i < acceptedCount; i++) {
            if (accepted[i].equalsIgnoreCase(given)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String correctAnswerText() {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < acceptedCount; i++) {
            if (i > 0) {
                all.append(" / ");
            }
            all.append(accepted[i]);
        }
        return all.toString();
    }

    @Override
    public String toLine() {
        StringBuilder answers = new StringBuilder();
        for (int i = 0; i < acceptedCount; i++) {
            if (i > 0) {
                answers.append(";");
            }
            answers.append(FileStore.saveValue(accepted[i]));
        }
        return "FIB|" + FileStore.saveValue(id) + "|" + FileStore.saveValue(topic) + "|"
                + difficulty + "|" + FileStore.saveValue(text)
                + "|" + FileStore.saveValue(explanation) + "|" + answers;
    }
}
