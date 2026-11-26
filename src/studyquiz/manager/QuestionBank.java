package studyquiz.manager;


import studyquiz.model.FIBQuestion;
import studyquiz.model.MCQQuestion;
import studyquiz.model.OrderQuestion;
import studyquiz.model.Question;
import studyquiz.util.FileStore;

/**
 * QuestionBank.java
 * All SAVED questions (the question bank) in one plain array with a
 * counter. The bank is seeded with starter questions on first run,
 * grows when the AI generates good questions, and is saved to
 * data/questions.txt after every change.
 *
 * File format (data/questions.txt), one question per line:
 *   MCQ|id|topic|difficulty|text|explanation|opt1;opt2;opt3;opt4|answerLetter
 *   FIB|id|topic|difficulty|text|explanation|answer1;answer2
 *   ORDER|id|topic|difficulty|text|explanation|item1;item2;item3
 * For MCQ the FIRST option is the correct one unless answerLetter says
 * otherwise (the display order is shuffled for the student).
 */
public class QuestionBank {

    private static final int MAX_QUESTIONS = 2000;

    /** Question array + counter (STRICT assignment rule). */
    private Question[] questions;
    private int questionCount;

    public QuestionBank() {
        this.questions = new Question[MAX_QUESTIONS];
        this.questionCount = 0;
        load();
        if (questionCount == 0) {
            seed();
        }
    }

    /** Load questions.txt into the array. */
    private void load() {
        String[] lines = FileStore.readLines("questions.txt");
        for (int i = 0; i < lines.length && questionCount < MAX_QUESTIONS; i++) {
            Question question = Question.fromLine(lines[i]);
            if (question != null) {
                questions[questionCount] = question;
                questionCount++;
            }
        }
    }

    /** Save the whole array back to questions.txt. */
    public void save() {
        String[] lines = new String[questionCount];
        for (int i = 0; i < questionCount; i++) {
            lines[i] = questions[i].toLine();
        }
        FileStore.writeLines("questions.txt", lines);
    }

    /** Add one question to the bank (returns false when full). */
    public boolean add(Question question) {
        if (question == null || questionCount >= MAX_QUESTIONS) {
            return false;
        }
        questions[questionCount] = question;
        questionCount++;
        save();
        return true;
    }

    public int getQuestionCount() {
        return questionCount;
    }

    public Question getQuestion(int index) {
        return questions[index];
    }

    /**
     * Count how many saved questions exist for one topic
     * (case-insensitive contains match, both directions).
     */
    public int countTopic(String topic) {
        int count = 0;
        for (int i = 0; i < questionCount; i++) {
            if (topicMatches(questions[i], topic)) {
                count++;
            }
        }
        return count;
    }

    /** True when a question's topic matches the searched topic text. */
    private boolean topicMatches(Question question, String topic) {
        if (topic == null || topic.trim().isEmpty()) {
            return false;
        }
        String wanted = topic.trim().toLowerCase();
        String have = question.getTopic().toLowerCase();
        return have.indexOf(wanted) >= 0 || wanted.indexOf(have) >= 0;
    }

    /**
     * Collect up to max questions for a topic into the given array.
     * Returns how many were found (loop-based search).
     */
    public Question[] findByTopic(String topic, int max) {
        Question[] found = new Question[Math.min(max, questionCount)];
        int foundCount = 0;
        for (int i = 0; i < questionCount && foundCount < found.length; i++) {
            if (topicMatches(questions[i], topic)) {
                found[foundCount] = questions[i];
                foundCount++;
            }
        }
        if (foundCount == 0) {
            return new Question[0];
        }
        Question[] exact = new Question[foundCount];
        for (int i = 0; i < foundCount; i++) {
            exact[i] = found[i];
        }
        return exact;
    }

    /**
     * List all distinct topics with their question counts.
     * Returns two parallel arrays: names[0..n-1] and counts[0..n-1].
     */
    public String[][] topicList() {
        String[] names = new String[questionCount];
        int[] counts = new int[questionCount];
        int distinct = 0;
        for (int i = 0; i < questionCount; i++) {
            String topic = questions[i].getTopic();
            int existing = -1;
            for (int j = 0; j < distinct; j++) {
                if (names[j].equalsIgnoreCase(topic)) {
                    existing = j;
                    break;
                }
            }
            if (existing >= 0) {
                counts[existing]++;
            } else {
                names[distinct] = topic;
                counts[distinct] = 1;
                distinct++;
            }
        }
        String[][] result = new String[2][];
        result[0] = new String[distinct];
        result[1] = new String[distinct];
        for (int i = 0; i < distinct; i++) {
            result[0][i] = names[i];
            result[1][i] = String.valueOf(counts[i]);
        }
        return result;
    }

    /**
     * Starter questions for the very first run, so the app is useful
     * even before the AI has generated anything.
     */
    private void seed() {
        // Java OOP
        add(new MCQQuestion("Q1", "Java OOP", "EASY",
                "Which keyword creates a new object in Java?",
                "The new keyword allocates memory for the object and calls its constructor.",
                "new;create;make;object", "A"));
        add(new MCQQuestion("Q2", "Java OOP", "MEDIUM",
                "Which concept lets a subclass provide its own version of a method inherited from its parent?",
                "Overriding replaces the parent version in the subclass. Overloading is several methods with the same name but different parameters in one class.",
                "Method overriding;Method overloading;Encapsulation;Type casting", "A"));
        add(new FIBQuestion("Q3", "Java OOP", "EASY",
                "A class that cannot be instantiated and may contain abstract methods is called an ______ class.",
                "An abstract class is declared with the abstract keyword.",
                "abstract"));
        add(new OrderQuestion("Q4", "Java OOP", "MEDIUM",
                "Put these steps for creating and using an object in the correct order.",
                "A class must exist first, then a constructor, then new, and only then can you call methods.",
                "Declare the class;Write a constructor;Create an object with new;Call a method on the object"));
        add(new MCQQuestion("Q5", "Java OOP", "HARD",
                "What does polymorphism allow?",
                "Polymorphism lets code call the same method on different objects and get behaviour specific to each class.",
                "One interface with many forms of behaviour;Hiding fields with private;Copying code between classes;Running code without compiling", "A"));
        add(new FIBQuestion("Q6", "Java OOP", "MEDIUM",
                "The keyword used to inherit from another class in Java is ______.",
                "class Dog extends Animal makes Dog a subclass of Animal.",
                "extends"));

        // Database Management
        add(new MCQQuestion("Q7", "Database Management", "MEDIUM",
                "Which SQL command retrieves data from a table?",
                "SELECT reads rows. INSERT adds, UPDATE changes, DELETE removes.",
                "SELECT;INSERT;UPDATE;DELETE", "A"));
        add(new FIBQuestion("Q8", "Database Management", "EASY",
                "A ______ key uniquely identifies each row in a table.",
                "The primary key must be unique and not null for every row.",
                "primary"));
        add(new OrderQuestion("Q9", "Database Management", "MEDIUM",
                "Arrange the parts of a basic SQL query in the order they must be written.",
                "SQL requires SELECT first, then FROM, then WHERE, and finally ORDER BY.",
                "SELECT;FROM;WHERE;ORDER BY"));
        add(new MCQQuestion("Q10", "Database Management", "HARD",
                "Which normal form removes partial dependencies on a composite key?",
                "Second normal form requires every non-key column to depend on the whole key.",
                "First normal form;Second normal form;Third normal form;Boyce-Codd normal form", "B"));
    }
}
