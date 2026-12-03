package studyquiz;

import java.io.IOException;

import studyquiz.ai.AIHelper;
import studyquiz.console.ConsoleMenu;
import studyquiz.http.QuizServer;
import studyquiz.manager.FlagManager;
import studyquiz.manager.MaterialManager;
import studyquiz.manager.MistakeManager;
import studyquiz.manager.ProgressManager;
import studyquiz.manager.QuestionBank;
import studyquiz.manager.QuizManager;
import studyquiz.manager.RevisionPlannerManager;
import studyquiz.manager.TutorManager;
import studyquiz.manager.UserManager;

/**
 * Main.java
 * Application entry point. Starts the web server (the main interface)
 * and then opens the Scanner console menu (the second interface required
 * by the assignment). Both share the exact same manager objects, so the
 * business rules exist only once.
 *
 * How to run (from the project root):
 *   java -cp out src/studyquiz/Main.java        (run directly)
 * or compiled:
 *   javac -d out $(find src -name '*.java') && java -cp out studyquiz.Main
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("Starting StudyQuiz...");

        // Shared business logic (one instance, used by BOTH interfaces).
        UserManager users = new UserManager();
        QuestionBank bank = new QuestionBank();
        ProgressManager progress = new ProgressManager();
        MaterialManager materials = new MaterialManager();
        FlagManager flags = new FlagManager();
        MistakeManager mistakes = new MistakeManager();
        RevisionPlannerManager planner = new RevisionPlannerManager();
        AIHelper ai = new AIHelper();
        TutorManager tutor = new TutorManager(ai, materials, progress, mistakes);
        QuizManager quizzes = new QuizManager(bank, progress, materials, ai, mistakes);

        // 1. Start the web server (the main user interface).
        try {
            QuizServer server = new QuizServer(users, bank, progress, materials,
                    quizzes, flags, mistakes, planner, tutor);
            server.start();
        } catch (IOException error) {
            System.err.println("Could not start the server: " + error.getMessage());
            System.err.println("Is port " + QuizServer.PORT + " already in use?");
            return;
        }

        // 2. Run the console menu in the same process.
        ConsoleMenu menu = new ConsoleMenu(users, quizzes, progress, materials,
                ai, flags, mistakes, planner, tutor);
        menu.run();

        System.out.println("StudyQuiz stopped.");
    }
}
