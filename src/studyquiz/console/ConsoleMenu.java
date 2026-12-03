package studyquiz.console;

import java.util.Scanner;

import studyquiz.ai.AIHelper;
import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.DuplicateUserException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.exceptions.LoginFailedException;
import studyquiz.exceptions.QuestionNotFoundException;
import studyquiz.exceptions.UnsupportedFileException;
import studyquiz.manager.FlagManager;
import studyquiz.manager.MaterialManager;
import studyquiz.manager.MistakeManager;
import studyquiz.manager.ProgressManager;
import studyquiz.manager.QuizManager;
import studyquiz.manager.RevisionPlannerManager;
import studyquiz.manager.TutorManager;
import studyquiz.manager.UserManager;
import studyquiz.model.Attempt;
import studyquiz.model.ExamGoal;
import studyquiz.model.Mistake;
import studyquiz.model.Question;
import studyquiz.model.QuizSession;
import studyquiz.model.RevisionTask;
import studyquiz.model.StudyMaterial;
import studyquiz.model.User;

/**
 * ConsoleMenu.java
 * The Scanner-based text menu (assignment requirement). It is a fully
 * working second interface to the SAME business logic the website uses:
 * UserManager, QuizManager, ProgressManager, MaterialManager and
 * FlagManager. Nothing is duplicated - only the input/output differs.
 */
public class ConsoleMenu {

    private final Scanner scanner;
    private final UserManager users;
    private final QuizManager quizzes;
    private final ProgressManager progress;
    private final MaterialManager materials;
    private final AIHelper ai;
    private final FlagManager flags;
    private final MistakeManager mistakes;
    private final RevisionPlannerManager planner;
    private final TutorManager tutor;

    /** The user currently "logged in" in this console session. */
    private User currentUser;

    public ConsoleMenu(UserManager users, QuizManager quizzes,
                       ProgressManager progress, MaterialManager materials, AIHelper ai,
                       FlagManager flags) {
        this(users, quizzes, progress, materials, ai, flags,
                new MistakeManager(), new RevisionPlannerManager(), null);
    }

    public ConsoleMenu(UserManager users, QuizManager quizzes,
                       ProgressManager progress, MaterialManager materials, AIHelper ai,
                       FlagManager flags, MistakeManager mistakes,
                       RevisionPlannerManager planner, TutorManager tutor) {
        this.scanner = new Scanner(System.in);
        this.users = users;
        this.quizzes = quizzes;
        this.progress = progress;
        this.materials = materials;
        this.ai = ai;
        this.flags = flags;
        this.mistakes = mistakes;
        this.planner = planner;
        this.tutor = tutor != null ? tutor : new TutorManager(ai, materials, progress, mistakes);
        this.currentUser = null;
    }

    /** Run the menu loop until the user quits. */
    public void run() {
        System.out.println("==========================================");
        System.out.println("  StudyMate - Personal AI Study Companion");
        System.out.println("==========================================");
        boolean running = true;
        while (running) {
            printMenu();
            String choice = readLine("Choose an option: ");
            switch (choice) {
                case "1": playQuiz(); break;
                case "2": currentUser = register(); break;
                case "3": currentUser = login(); break;
                case "4": if (confirmLogout()) { currentUser = null; } break;
                case "5": showMyProgress(); break;
                case "6": showFlagged(); break;
                case "7": showLeaderboard(); break;
                case "8": uploadMaterial(); break;
                case "9": askAiTutor(); break;
                case "10": showMistakeNotebookAndGaps(); break;
                case "11": revisionPlannerMenu(); break;
                case "0":
                    running = false;
                    System.out.println("Goodbye! (The web server keeps running.)");
                    break;
                default:
                    System.out.println("Please choose a number from the menu.");
            }
        }
    }

    private void printMenu() {
        System.out.println();
        System.out.println("------------ MENU ------------");
        System.out.println("1. Play a quiz (AI or my material)");
        System.out.println("2. Create an account");
        System.out.println("3. Log in");
        System.out.println("4. Log out");
        System.out.println("5. Show my progress");
        System.out.println("6. Review my flagged questions");
        System.out.println("7. Show leaderboard");
        System.out.println("8. Upload study material (file path)");
        System.out.println("9. Ask AI Personal Tutor");
        System.out.println("10. Mistake Notebook & Knowledge Gap Tracker");
        System.out.println("11. Personalized AI Revision Planner");
        System.out.println("0. Exit console menu");
        if (currentUser == null) {
            System.out.println("(playing as guest - enter 3 to track progress)");
        } else {
            System.out.println("(logged in: " + currentUser.getDisplayName() + ")");
        }
    }

    /** Read one trimmed line safely. */
    private String readLine(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            return "0"; // input closed -> quit gracefully
        }
        return scanner.nextLine().trim();
    }

    /** Read one int safely (never crashes on bad input). */
    private int readInt(String prompt, int min, int max) {
        while (true) {
            String raw = readLine(prompt);
            try {
                int value = Integer.parseInt(raw);
                if (value >= min && value <= max) {
                    return value;
                }
                System.out.println("Please enter a number between " + min + " and " + max + ".");
            } catch (NumberFormatException error) {
                System.out.println("That is not a number. Try again.");
            }
        }
    }

    /* ---------- quiz ---------- */

    /** Ask for a difficulty (EASY/MEDIUM/HARD/ANY); never crashes on bad input. */
    private String readDifficulty() {
        while (true) {
            System.out.println("Difficulty: 1 = any, 2 = easy, 3 = medium, 4 = hard");
            int choice = readInt("Difficulty: ", 1, 4);
            if (choice == 1) { return "ANY"; }
            if (choice == 2) { return "EASY"; }
            if (choice == 3) { return "MEDIUM"; }
            return "HARD";
        }
    }

    /** Ask whether the quiz is timed (60 seconds per question). */
    private boolean readTimed() {
        System.out.println("Timed quiz (60 seconds per question)? 1 = no, 2 = yes");
        return readInt("Timed: ", 1, 2) == 2;
    }

    /** Play one whole quiz in the console. */
    private void playQuiz() {
        User player = ensureUser();
        System.out.println("Question source: 1 = AI topic, 2 = my material");
        int sourceChoice = readInt("Source: ", 1, 2);
        String difficulty = readDifficulty();
        boolean timed = readTimed();
        int defaultCount = 5;

        try {
            QuizSession session;
            if (sourceChoice == 1) {
                String topic = readLine("Topic for the AI (e.g. Trigonometric Identities): ");
                int count = readInt("How many questions (5-20): ", 5, 20);
                session = quizzes.startQuiz(player, "AI", topic, null,
                        difficulty, count, timed);
            } else {
                StudyMaterial[] mine = materials.materialsOf(userIdOf(player));
                if (mine.length == 0) {
                    System.out.println("You have no uploaded materials. Use option 8 first.");
                    return;
                }
                for (int i = 0; i < mine.length; i++) {
                    System.out.println((i + 1) + ". " + mine[i].getFileName()
                            + " (" + mine[i].getKind() + ")");
                }
                int pick = readInt("Which material: ", 1, mine.length);
                session = quizzes.startQuiz(player, "MATERIAL", null,
                        mine[pick - 1].getMaterialId(), difficulty, defaultCount, timed);
            }

            // Question loop
            for (int i = 0; i < session.getQuestionCount(); i++) {
                askOneQuestion(player, session, i);
            }

            // Finish
            Attempt attempt = quizzes.finishQuiz(player, session.getSessionId());
            System.out.println();
            System.out.println("===== QUIZ FINISHED =====");
            System.out.println("Score: " + attempt.getCorrect() + "/" + attempt.getTotal()
                    + " (" + attempt.accuracy() + "%)");
            System.out.println("Time: " + attempt.getSecondsTaken() + " seconds");
            if (attempt.getPointsEarned() > 0) {
                System.out.println("Points earned: " + attempt.getPointsEarned());
            }
        } catch (AIServiceException error) {
            // AI down: keep the app alive, show the fallback message.
            System.out.println("AI FALLBACK: " + error.getMessage());
            System.out.println("You can upload study material and quiz from that instead (option 8 + 1).");
        } catch (QuestionNotFoundException error) {
            // The session expired between questions; the quiz is over.
            System.out.println("Quiz problem: " + error.getMessage());
        } catch (InvalidInputException error) {
            System.out.println("Could not start the quiz: " + error.getMessage());
        }
    }

    /** Show and check ONE question of the session. */
    private void askOneQuestion(User player, QuizSession session, int index) {
        Question question = session.getQuestion(index);
        System.out.println();
        System.out.println("Question " + (index + 1) + " of " + session.getQuestionCount()
                + " [" + question.getType() + " / " + question.getDifficulty() + "]");
        System.out.println(question.getText());

        if (question instanceof studyquiz.model.MCQQuestion) {
            studyquiz.model.MCQQuestion mcq = (studyquiz.model.MCQQuestion) question;
            for (int o = 0; o < mcq.getOptionCount(); o++) {
                System.out.println("  " + mcq.getOptionId(o) + ". " + mcq.getOptionText(o));
            }
        } else if (question instanceof studyquiz.model.OrderQuestion) {
            studyquiz.model.OrderQuestion order = (studyquiz.model.OrderQuestion) question;
            String[] shuffled = order.shuffledItemIds();
            for (int o = 0; o < shuffled.length; o++) {
                int originalIndex = Integer.parseInt(shuffled[o]) - 1;
                System.out.println("  " + (o + 1) + ". " + order.getItem(originalIndex));
            }
            System.out.println("  (Type the displayed line numbers in the correct order,");
            System.out.println("   separated by commas, e.g. 2,1,3)");
        }
        System.out.println(question.getInstructions());

        String answer = readLine("Your answer (or type F to flag this question for review): ");
        if (answer.equalsIgnoreCase("F")) {
            flagCurrent(player, session.getSessionId(), question.getId());
            return;
        }
        try {
            QuizManager.AnswerResult result =
                    quizzes.checkAnswer(currentUser(), session.getSessionId(),
                            question.getId(), answer);
            System.out.println(result.correct
                    ? "Correct! " + result.explanation
                    : "Not quite. Correct answer: " + result.correctAnswer
                            + ". " + result.explanation);
            if (result.pointsEarned > 0) {
                System.out.println("(+" + result.pointsEarned + " points)");
            }
        } catch (QuestionNotFoundException error) {
            System.out.println("Question problem: " + error.getMessage());
        } catch (InvalidInputException error) {
            System.out.println(error.getMessage());
        }
    }

    /** Flag the current question so the student can review it later. */
    private void flagCurrent(User player, String sessionId, String questionId) {
        try {
            boolean added = quizzes.flagQuestion(flags, userIdOf(player), sessionId, questionId);
            System.out.println(added
                    ? "Flagged. Review it later with menu option 6."
                    : "You already flagged this question.");
        } catch (QuestionNotFoundException error) {
            System.out.println(error.getMessage());
        }
    }

    /** List this user's flagged questions for review (with correct answers). */
    private void showFlagged() {
        User user = currentUser;
        if (user == null) {
            System.out.println("Log in first (option 3) to see your flagged questions.");
            return;
        }
        studyquiz.model.FlaggedQuestion[] mine = flags.flagsOf(user.getUserId());
        if (mine.length == 0) {
            System.out.println("No flagged questions. Type F during a quiz to flag one.");
            return;
        }
        System.out.println("Your flagged questions (" + mine.length + "):");
        for (int i = 0; i < mine.length; i++) {
            System.out.println();
            System.out.println((i + 1) + ". [" + mine[i].getTopic() + " / "
                    + mine[i].getDifficulty() + "] flagged at " + mine[i].getFlaggedAt());
            System.out.println("   " + mine[i].getQuestionText());
            System.out.println("   Correct answer: " + mine[i].getCorrectAnswer());
        }
        String removeId = readLine("Type a number to remove it from the list (or Enter to keep all): ");
        try {
            int pick = Integer.parseInt(removeId);
            if (pick >= 1 && pick <= mine.length) {
                flags.remove(user.getUserId(), mine[pick - 1].getFlagId());
                System.out.println("Removed from your review list.");
            }
        } catch (NumberFormatException error) {
            // empty or invalid input keeps all flags
        }
    }

    /* ---------- users ---------- */

    /** Make sure a user exists (create a guest when nobody is logged in). */
    private User ensureUser() {
        if (currentUser != null) {
            return currentUser;
        }
        User guest = users.createGuest();
        System.out.println("(A guest id " + guest.getUserId() + " was created for this quiz.)");
        return guest;
    }

    /** The user to score with (guest of the session or logged-in member). */
    private User currentUser() {
        return currentUser == null ? null : currentUser;
    }

    private String userIdOf(User user) {
        return user == null ? "" : user.getUserId();
    }

    /** Register a new account from console input. */
    private User register() {
        String displayName = readLine("Display name: ");
        String username = readLine("Username (3-20 letters/digits): ");
        String password = readLine("Password (min 6 characters): ");
        try {
            User member = users.register(displayName, username, password, null);
            System.out.println("Welcome, " + member.getDisplayName() + "!");
            return member;
        } catch (InvalidInputException error) {
            System.out.println("Invalid account details: " + error.getMessage());
            return currentUser;
        } catch (DuplicateUserException error) {
            System.out.println(error.getMessage());
            return currentUser;
        }
    }

    /** Log in from console input. */
    private User login() {
        String username = readLine("Username: ");
        String password = readLine("Password: ");
        try {
            User member = users.login(username, password);
            System.out.println("Welcome back, " + member.getDisplayName() + "!");
            return member;
        } catch (LoginFailedException error) {
            System.out.println(error.getMessage());
            return currentUser;
        }
    }

    private boolean confirmLogout() {
        if (currentUser == null) {
            System.out.println("You are not logged in.");
            return false;
        }
        System.out.println("Logged out " + currentUser.getDisplayName() + ".");
        return true;
    }

    /* ---------- progress ---------- */

    private void showMyProgress() {
        User user = currentUser;
        if (user == null) {
            System.out.println("Log in first (option 4) to see your progress.");
            return;
        }
        String id = user.getUserId();
        System.out.println("Progress for " + user.getDisplayName() + ":");
        System.out.println("  Quizzes: " + progress.quizCount(id));
        System.out.println("  Questions answered: " + progress.questionsAnswered(id));
        System.out.println("  Correct: " + progress.correctCount(id));
        System.out.println("  Accuracy: " + progress.accuracy(id) + "%");
        System.out.println("  Study time: " + (progress.studySeconds(id) / 60) + " minutes");

        // Save the progress report file (text file requirement).
        String fileName;
        try {
            fileName = progress.writeReport(id, user.getDisplayName());
            System.out.println("  Report saved to data/" + fileName);
        } catch (studyquiz.exceptions.DataFileException error) {
            System.out.println("  Report could not be saved: " + error.getMessage());
        }
    }

    private void showLeaderboard() {
        String[][] entries = progress.leaderboard(users, 10);
        System.out.println("Leaderboard (top 10):");
        if (entries.length == 0) {
            System.out.println("  No members yet.");
            return;
        }
        for (int i = 0; i < entries.length; i++) {
            System.out.printf("  %2d. %-20s %5s points, %s quizzes%n",
                    Integer.parseInt(entries[i][0]), entries[i][1],
                    entries[i][2], entries[i][3]);
        }
    }

    /* ---------- materials ---------- */

    private void uploadMaterial() {
        User user = ensureUser();
        String pathText = readLine("Path to a PDF, PPTX or TXT file: ");
        java.nio.file.Path path = java.nio.file.Path.of(pathText);
        if (!java.nio.file.Files.exists(path)) {
            System.out.println("File not found: " + pathText);
            return;
        }
        try {
            byte[] bytes = java.nio.file.Files.readAllBytes(path);
            StudyMaterial material = materials.store(user.getUserId(),
                    path.getFileName().toString(), bytes);
            System.out.println("Stored " + material.getFileName()
                    + " (" + material.getKind() + ", "
                    + material.getCharacters() + " characters).");
            System.out.println("It is now available for MATERIAL quizzes.");
        } catch (UnsupportedFileException error) {
            System.out.println(error.getMessage());
        } catch (InvalidInputException error) {
            System.out.println(error.getMessage());
        } catch (java.io.IOException error) {
            System.out.println("Could not read the file: " + error.getMessage());
        }
    }

    /* ---------- AI Personal Tutor ---------- */

    private void askAiTutor() {
        User user = ensureUser();
        StudyMaterial[] mine = materials.materialsOf(user.getUserId());
        String materialId = "";
        if (mine.length > 0) {
            System.out.println("Your uploaded materials:");
            System.out.println("  0. None (general study mode)");
            for (int i = 0; i < mine.length; i++) {
                System.out.println("  " + (i + 1) + ". " + mine[i].getFileName());
            }
            int pick = readInt("Use a material as context (0-" + mine.length + "): ", 0, mine.length);
            if (pick > 0) {
                materialId = mine[pick - 1].getMaterialId();
            }
        }
        String topic = readLine("Topic (optional): ");
        System.out.println("Mode: 1 = Hint first (guide me), 2 = Full step-by-step explanation");
        String mode = readInt("Mode: ", 1, 2) == 1 ? "HINT" : "EXPLAIN";
        String question = readLine("Your question: ");
        try {
            String[] result = tutor.askTutor(user.getUserId(), question, topic, materialId, mode);
            System.out.println();
            System.out.println("[" + result[1] + " | " + mode + "]");
            System.out.println(result[0]);
        } catch (InvalidInputException error) {
            System.out.println(error.getMessage());
        } catch (AIServiceException error) {
            System.out.println("AI Tutor unavailable right now: " + error.getMessage());
            System.out.println("You can still review your Mistake Notebook or Revision Planner.");
        }
    }

    /* ---------- AI Mistake Notebook & Knowledge Gap Tracker ---------- */

    private void showMistakeNotebookAndGaps() {
        User user = ensureUser();
        String uid = user.getUserId();

        System.out.println();
        System.out.println("=== Knowledge Gap Tracker ===");
        String[][] mastery = progress.topicMastery(uid, mistakes);
        if (mastery.length == 0) {
            System.out.println("  No quiz history yet. Complete a quiz to measure topic mastery.");
        } else {
            for (int i = 0; i < mastery.length; i++) {
                System.out.printf("  - %-26s %5s%%  [%-17s]  (%s unresolved mistakes)%n",
                        mastery[i][0], mastery[i][1], mastery[i][2], mastery[i][4]);
            }
        }

        System.out.println();
        System.out.println("=== AI Mistake Notebook (Unresolved) ===");
        Mistake[] open = mistakes.mistakesOf(uid, "", false);
        if (open.length == 0) {
            System.out.println("  No unresolved mistakes. Great job!");
            return;
        }
        for (int i = 0; i < open.length; i++) {
            Mistake m = open[i];
            System.out.println("  " + (i + 1) + ". [" + m.getTopic() + " | " + m.getDifficulty() + "] "
                    + m.getQuestionText());
            System.out.println("     Your answer: " + m.getStudentAnswer()
                    + " | Correct: " + m.getCorrectAnswer());
        }
        int mark = readInt("Mark a mistake as mastered (1-" + open.length + ", or 0 to skip): ",
                0, open.length);
        if (mark > 0) {
            mistakes.setResolved(uid, open[mark - 1].getMistakeId(), true);
            System.out.println("Marked as mastered!");
        }
    }

    /* ---------- Personalized AI Revision Planner ---------- */

    private void revisionPlannerMenu() {
        User user = ensureUser();
        String uid = user.getUserId();
        ExamGoal[] examList = planner.examsOf(uid);
        System.out.println();
        System.out.println("=== Personalized Revision Planner ===");
        if (examList.length == 0) {
            System.out.println("  No exam plans yet.");
        } else {
            for (int i = 0; i < examList.length; i++) {
                ExamGoal g = examList[i];
                System.out.println("  " + (i + 1) + ". " + g.getSubject()
                        + " — Exam on " + g.getExamDate()
                        + " (" + RevisionPlannerManager.daysUntil(g.getExamDate()) + " days left, "
                        + g.getDailyMinutes() + " min/day)");
                RevisionTask[] taskList = planner.tasksOf(uid, g.getExamId());
                for (int j = 0; j < taskList.length; j++) {
                    RevisionTask t = taskList[j];
                    System.out.println("       [" + (t.isDone() ? "x" : " ") + "] "
                            + t.getTopic() + " (" + t.getMinutes() + " min, "
                            + t.getPriority() + ") - " + t.getReason());
                }
            }
        }
        System.out.println("1. Add new exam & generate today's plan");
        System.out.println("0. Back to main menu");
        if (readInt("Choose: ", 0, 1) == 1) {
            String subject = readLine("Exam / subject name: ");
            String examDate = readLine("Exam date (YYYY-MM-DD): ");
            int mins = readInt("Daily study minutes (30-480): ", 30, 480);
            String topics = readLine("Syllabus topics (comma-separated, optional): ");
            try {
                ExamGoal created = planner.createExamAndPlan(uid, subject, examDate, mins,
                        topics, progress, mistakes);
                RevisionTask[] todayTasks = planner.tasksOf(uid, created.getExamId());
                System.out.println("Plan created for " + created.getSubject() + ":");
                for (int i = 0; i < todayTasks.length; i++) {
                    System.out.println("  - " + todayTasks[i].getTopic()
                            + ": " + todayTasks[i].getMinutes() + " min ("
                            + todayTasks[i].getReason() + ")");
                }
            } catch (InvalidInputException error) {
                System.out.println(error.getMessage());
            }
        }
    }
}
