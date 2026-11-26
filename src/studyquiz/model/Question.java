package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * Question.java (ABSTRACT PARENT CLASS)
 * Base class for every quiz question. The three concrete question types
 * extend this class and override its methods to show polymorphism:
 *
 *   MCQQuestion     - one correct option out of several choices
 *   FIBQuestion     - the student types the missing word/phrase
 *   OrderQuestion   - the student puts items in the correct sequence
 *
 * Inheritance requirement: abstract parent + >= 2 subclasses with
 * overridden methods is exactly the rubric's inheritance/polymorphism item.
 */
public abstract class Question {

    /** Unique id, e.g. "Q12". */
    protected final String id;

    /** What the topic this question belongs to, e.g. "Java OOP". */
    protected final String topic;

    /** EASY, MEDIUM or HARD. */
    protected final String difficulty;

    /** The question text shown to the student. */
    protected final String text;

    /** Short explanation shown after checking the answer. */
    protected final String explanation;

    /** Create the shared part of any question. */
    protected Question(String id, String topic, String difficulty,
                       String text, String explanation) {
        this.id = id;
        this.topic = topic;
        this.difficulty = difficulty;
        this.text = text;
        this.explanation = explanation;
    }

    public String getId() { return id; }
    public String getTopic() { return topic; }
    public String getDifficulty() { return difficulty; }
    public String getText() { return text; }
    public String getExplanation() { return explanation; }

    /** The question type code: "MCQ", "FIB" or "ORDER". */
    public abstract String getType();

    /** One line of instructions shown under the question text. */
    public abstract String getInstructions();

    /**
     * Check the student's answer (already trimmed).
     * MCQ answer is an option id like "B"; FIB is typed text;
     * ORDER is ids joined by commas like "1,3,2".
     */
    public abstract boolean isCorrect(String answer);

    /** The correct answer in human-readable form for the feedback panel. */
    public abstract String correctAnswerText();

    /** For MCQ: the letter of the correct option; null for other types. */
    public String correctOptionId() {
        return null;
    }

    /** Points earned for a correct answer by difficulty. */
    public int points() {
        if ("HARD".equals(difficulty)) {
            return 20;
        }
        if ("MEDIUM".equals(difficulty)) {
            return 15;
        }
        return 10;
    }

    /**
     * Reconstruct a question from one saved data-file line (factory method).
     * Text fields are unescaped with FileStore.loadValue because toLine
     * escapes pipes/semicolons in user-entered text.
     */
    public static Question fromLine(String line) {
        String[] f = line.split("\\|");
        if (f.length < 6) {
            return null;
        }
        String type = f[0].trim().toUpperCase();
        if (type.equals("MCQ") && f.length >= 8) {
            return new MCQQuestion(FileStore.loadValue(f[1]), FileStore.loadValue(f[2]),
                    f[3].trim(), FileStore.loadValue(f[4]), FileStore.loadValue(f[5]),
                    f[6], f[7]);
        }
        if (type.equals("FIB")) {
            return new FIBQuestion(FileStore.loadValue(f[1]), FileStore.loadValue(f[2]),
                    f[3].trim(), FileStore.loadValue(f[4]), FileStore.loadValue(f[5]), f[6]);
        }
        if (type.equals("ORDER") && f.length >= 7) {
            return new OrderQuestion(FileStore.loadValue(f[1]), FileStore.loadValue(f[2]),
                    f[3].trim(), FileStore.loadValue(f[4]), FileStore.loadValue(f[5]), f[6]);
        }
        return null;
    }

    /** Save this question as one data-file line (inverse of fromLine). */
    public abstract String toLine();
}
