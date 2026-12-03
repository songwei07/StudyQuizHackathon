package studyquiz.manager;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

import studyquiz.ai.AIHelper;
import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.model.ExamGoal;
import studyquiz.model.RevisionTask;
import studyquiz.util.FileStore;

/**
 * RevisionPlannerManager.java
 * Personalized AI Revision Planner backed by plain Java arrays + counters
 * (STRICT assignment rule: no Java collections).
 *
 * Stores upcoming exams in data/exams.txt and generated daily study blocks
 * in data/revision_tasks.txt. Allocates daily study minutes deterministically
 * from Knowledge Gap Tracker mastery + unresolved Mistake Notebook items so
 * weak topics always get the highest share of time.
 */
public class RevisionPlannerManager {

    private static final int MAX_EXAMS = 300;
    private static final int MAX_TASKS = 2000;

    /** Exam array + counter (STRICT assignment rule). */
    private ExamGoal[] exams;
    private int examCount;

    /** Revision task array + counter (STRICT assignment rule). */
    private RevisionTask[] tasks;
    private int taskCount;

    public RevisionPlannerManager() {
        this.exams = new ExamGoal[MAX_EXAMS];
        this.examCount = 0;
        this.tasks = new RevisionTask[MAX_TASKS];
        this.taskCount = 0;
        load();
    }

    private void load() {
        String[] examLines = FileStore.readLines("exams.txt");
        for (int i = 0; i < examLines.length && examCount < MAX_EXAMS; i++) {
            ExamGoal goal = ExamGoal.fromLine(examLines[i]);
            if (goal != null) {
                exams[examCount] = goal;
                examCount++;
            }
        }
        String[] taskLines = FileStore.readLines("revision_tasks.txt");
        for (int i = 0; i < taskLines.length && taskCount < MAX_TASKS; i++) {
            RevisionTask task = RevisionTask.fromLine(taskLines[i]);
            if (task != null) {
                tasks[taskCount] = task;
                taskCount++;
            }
        }
    }

    private void saveExams() {
        String[] lines = new String[examCount];
        for (int i = 0; i < examCount; i++) {
            lines[i] = exams[i].toLine();
        }
        FileStore.writeLines("exams.txt", lines);
    }

    private void saveTasks() {
        String[] lines = new String[taskCount];
        for (int i = 0; i < taskCount; i++) {
            lines[i] = tasks[i].toLine();
        }
        FileStore.writeLines("revision_tasks.txt", lines);
    }

    /** Find one exam by id. */
    public synchronized ExamGoal findExam(String examId) {
        if (examId == null) {
            return null;
        }
        for (int i = 0; i < examCount; i++) {
            if (exams[i].getExamId().equals(examId)) {
                return exams[i];
            }
        }
        return null;
    }

    /** All exams for one user, sorted by soonest exam date first. */
    public synchronized ExamGoal[] examsOf(String userId) {
        if (userId == null) {
            return new ExamGoal[0];
        }
        int count = 0;
        for (int i = 0; i < examCount; i++) {
            if (exams[i].getUserId().equals(userId)) {
                count++;
            }
        }
        ExamGoal[] result = new ExamGoal[count];
        int index = 0;
        for (int i = 0; i < examCount; i++) {
            if (exams[i].getUserId().equals(userId)) {
                result[index] = exams[i];
                index++;
            }
        }
        // Selection sort by examDate ascending (soonest first)
        for (int i = 0; i < count - 1; i++) {
            int pick = i;
            for (int j = i + 1; j < count; j++) {
                if (result[j].getExamDate().compareTo(result[pick].getExamDate()) < 0) {
                    pick = j;
                }
            }
            if (pick != i) {
                ExamGoal temp = result[i];
                result[i] = result[pick];
                result[pick] = temp;
            }
        }
        return result;
    }

    /** Days remaining until an exam date (0 when today or past). */
    public static int daysUntil(String examDate) {
        try {
            LocalDate target = LocalDate.parse(examDate);
            long diff = ChronoUnit.DAYS.between(LocalDate.now(), target);
            return diff < 0 ? 0 : (int) diff;
        } catch (Exception error) {
            return 0;
        }
    }

    /**
     * Save a new exam goal and immediately build today's personalized
     * revision plan weighted by Knowledge Gap Tracker mastery + mistakes.
     */
    public synchronized ExamGoal createExamAndPlan(
            String userId, String subject, String examDate, int dailyMinutes,
            String topicsCsv, ProgressManager progress, MistakeManager mistakes)
            throws InvalidInputException {
        String cleanSubject = subject == null ? "" : subject.trim();
        if (cleanSubject.isEmpty()) {
            throw new InvalidInputException("Please enter an exam or subject name.");
        }
        if (cleanSubject.length() > 80) {
            cleanSubject = cleanSubject.substring(0, 80);
        }
        String cleanDate = examDate == null ? "" : examDate.trim();
        try {
            LocalDate parsed = LocalDate.parse(cleanDate);
            if (parsed.isBefore(LocalDate.now())) {
                throw new InvalidInputException("Exam date must be today or in the future.");
            }
        } catch (DateTimeParseException error) {
            throw new InvalidInputException("Please choose a valid exam date (YYYY-MM-DD).");
        }
        if (dailyMinutes < 30 || dailyMinutes > 480) {
            throw new InvalidInputException("Daily study time must be between 30 and 480 minutes.");
        }
        if (examCount >= MAX_EXAMS) {
            throw new InvalidInputException("Exam planner limit reached. Delete an older exam first.");
        }

        String examId = "EX" + System.currentTimeMillis() % 100000000;
        while (findExam(examId) != null) {
            examId = examId + "0";
        }
        String cleanTopics = topicsCsv == null ? "" : topicsCsv.trim();
        ExamGoal goal = new ExamGoal(examId, userId, cleanSubject, cleanDate,
                dailyMinutes, cleanTopics, FileStore.timestamp());
        exams[examCount] = goal;
        examCount++;
        saveExams();

        regeneratePlanForExam(userId, goal, progress, mistakes);
        return goal;
    }

    /**
     * Rebuild today's revision tasks for one exam using:
     * 1) Weakest topics from Knowledge Gap Tracker (weight 3 for <60%, weight 2 for 60-79%, weight 1 for >=80%)
     * 2) Syllabus topics entered by the student (weight 2 when not yet quizzed)
     * 3) Dedicated block for unresolved Mistake Notebook review when mistakes exist
     */
    public synchronized RevisionTask[] regeneratePlanForExam(
            String userId, ExamGoal goal, ProgressManager progress, MistakeManager mistakes) {
        String today = FileStore.today();
        removeTasksForExamOnDate(userId, goal.getExamId(), today);

        // Collect candidate topics in parallel plain arrays (up to 8 blocks)
        String[] candTopics = new String[8];
        int[] candWeights = new int[8];
        String[] candPriority = new String[8];
        String[] candReason = new String[8];
        int candCount = 0;

        // 1. Add syllabus topics entered or selected by the student, checking mastery if available
        String[][] mastery = progress.topicMastery(userId, mistakes);
        boolean hasExplicitSyllabus = !goal.getTopicsCsv().isEmpty();
        if (hasExplicitSyllabus) {
            String[] rawTopics = goal.getTopicsCsv().split(",");
            for (int i = 0; i < rawTopics.length && candCount < 6; i++) {
                String t = rawTopics[i].trim();
                if (t.isEmpty() || containsIgnoreCase(candTopics, candCount, t)) {
                    continue;
                }
                int rowIdx = findTopicRow(mastery, t);
                if (rowIdx >= 0) {
                    double acc = Double.parseDouble(mastery[rowIdx][1]);
                    candTopics[candCount] = t;
                    candWeights[candCount] = weightForAccuracy(acc);
                    candPriority[candCount] = priorityForAccuracy(acc);
                    candReason[candCount] = "Mastery " + Math.round(acc) + "% (" + mastery[rowIdx][2] + ")";
                } else {
                    candTopics[candCount] = t;
                    candWeights[candCount] = 2;
                    candPriority[candCount] = "MEDIUM";
                    candReason[candCount] = "Selected syllabus topic — ready to practice";
                }
                candCount++;
            }
        }

        // 2. Only pull quiz-history topics that actually relate to this exam's subject
        // (never mix unrelated subjects like Java OOP into a Computing Math exam!).
        if (!hasExplicitSyllabus) {
            for (int i = 0; i < mastery.length && candCount < 5; i++) {
                String t = mastery[i][0];
                if (!topicMatchesSubject(t, goal.getSubject()) || containsIgnoreCase(candTopics, candCount, t)) {
                    continue;
                }
                double acc = Double.parseDouble(mastery[i][1]);
                candTopics[candCount] = t;
                candWeights[candCount] = weightForAccuracy(acc);
                candPriority[candCount] = priorityForAccuracy(acc);
                candReason[candCount] = "Matched from your quiz history (" + Math.round(acc) + "% mastery)";
                candCount++;
            }
        }

        // 3. Fallback tailored strictly to this exam's subject when no matching history or syllabus exists yet
        if (candCount == 0) {
            candTopics[0] = goal.getSubject() + " — Core concepts";
            candWeights[0] = 3;
            candPriority[0] = "HIGH";
            candReason[0] = "Build fundamentals first, then take a diagnostic quiz";
            candTopics[1] = goal.getSubject() + " — Worked examples";
            candWeights[1] = 2;
            candPriority[1] = "MEDIUM";
            candReason[1] = "Practice step-by-step problems and common traps";
            candTopics[2] = goal.getSubject() + " — Timed recap quiz";
            candWeights[2] = 1;
            candPriority[2] = "LOW";
            candReason[2] = "Test recall to uncover knowledge gaps for tomorrow";
            candCount = 3;
        }

        // 4. Add Mistake Notebook revision block ONLY for mistakes relevant to this exam/topics
        int relevantMistakes = countRelevantMistakes(userId, goal.getSubject(), candTopics, candCount, mistakes);
        if (relevantMistakes > 0 && candCount < 7) {
            candTopics[candCount] = "Mistake Notebook revision";
            candWeights[candCount] = 2;
            candPriority[candCount] = "HIGH";
            candReason[candCount] = relevantMistakes + " unresolved " + goal.getSubject()
                    + " mistake" + (relevantMistakes == 1 ? "" : "s") + " to retest";
            candCount++;
        }

        // Allocate dailyMinutes proportionally by weight (rounded to nearest 5 min, min 10 min)
        int totalWeight = 0;
        for (int i = 0; i < candCount; i++) {
            totalWeight += candWeights[i];
        }
        int totalBudget = goal.getDailyMinutes();
        int assigned = 0;
        int[] blockMinutes = new int[candCount];
        for (int i = 0; i < candCount; i++) {
            if (i == candCount - 1) {
                blockMinutes[i] = Math.max(10, totalBudget - assigned);
            } else {
                int raw = (int) Math.round((totalBudget * (double) candWeights[i]) / totalWeight);
                int rounded = Math.max(10, ((raw + 2) / 5) * 5);
                if (assigned + rounded > totalBudget - (candCount - 1 - i) * 10) {
                    rounded = Math.max(10, totalBudget - assigned - (candCount - 1 - i) * 10);
                }
                blockMinutes[i] = rounded;
                assigned += rounded;
            }
        }

        RevisionTask[] created = new RevisionTask[candCount];
        long baseId = System.currentTimeMillis() % 100000000;
        for (int i = 0; i < candCount; i++) {
            if (taskCount >= MAX_TASKS) {
                break;
            }
            String taskId = "RT" + baseId + "_" + i;
            RevisionTask task = new RevisionTask(
                    taskId, userId, goal.getExamId(), candTopics[i],
                    blockMinutes[i], candPriority[i], candReason[i], false, today);
            tasks[taskCount] = task;
            taskCount++;
            created[i] = task;
        }
        saveTasks();
        return created;
    }

    /** Today's tasks for one user (optionally filtered by examId). */
    public synchronized RevisionTask[] tasksOf(String userId, String examId) {
        if (userId == null) {
            return new RevisionTask[0];
        }
        int count = 0;
        for (int i = 0; i < taskCount; i++) {
            if (tasks[i].getUserId().equals(userId)
                    && (examId == null || examId.isEmpty() || tasks[i].getExamId().equals(examId))) {
                count++;
            }
        }
        RevisionTask[] result = new RevisionTask[count];
        int index = 0;
        for (int i = 0; i < taskCount; i++) {
            if (tasks[i].getUserId().equals(userId)
                    && (examId == null || examId.isEmpty() || tasks[i].getExamId().equals(examId))) {
                result[index] = tasks[i];
                index++;
            }
        }
        return result;
    }

    /** Toggle completion on one revision task (loop update). */
    public synchronized boolean setTaskDone(String userId, String taskId, boolean done) {
        for (int i = 0; i < taskCount; i++) {
            if (tasks[i].getTaskId().equals(taskId) && tasks[i].getUserId().equals(userId)) {
                tasks[i] = tasks[i].withDone(done);
                saveTasks();
                return true;
            }
        }
        return false;
    }

    /** Delete an exam and its tasks (loop shift). */
    public synchronized boolean deleteExam(String userId, String examId) {
        boolean removed = false;
        for (int i = 0; i < examCount; i++) {
            if (exams[i].getExamId().equals(examId) && exams[i].getUserId().equals(userId)) {
                for (int j = i + 1; j < examCount; j++) {
                    exams[j - 1] = exams[j];
                }
                exams[examCount - 1] = null;
                examCount--;
                removed = true;
                break;
            }
        }
        if (removed) {
            saveExams();
            removeAllTasksForExam(userId, examId);
        }
        return removed;
    }

    /** Re-attach guest exams and tasks to a member account upon login/signup. */
    public synchronized void reassign(String guestId, String memberId) {
        if (guestId == null || guestId.isEmpty() || memberId == null || memberId.isEmpty()) {
            return;
        }
        boolean examsChanged = false;
        for (int i = 0; i < examCount; i++) {
            if (exams[i].getUserId().equals(guestId)) {
                exams[i] = exams[i].withUserId(memberId);
                examsChanged = true;
            }
        }
        if (examsChanged) {
            saveExams();
        }
        boolean tasksChanged = false;
        for (int i = 0; i < taskCount; i++) {
            if (tasks[i].getUserId().equals(guestId)) {
                tasks[i] = tasks[i].withUserId(memberId);
                tasksChanged = true;
            }
        }
        if (tasksChanged) {
            saveTasks();
        }
    }

    /**
     * Ask AIHelper for a concise, personalized revision strategy for this exam.
     * Falls back cleanly via AIServiceException (never crashes the planner).
     */
    public String aiStudyAdvice(AIHelper ai, ExamGoal goal, RevisionTask[] currentTasks,
                                int unresolvedMistakes) throws AIServiceException {
        StringBuilder taskSummary = new StringBuilder();
        for (int i = 0; i < currentTasks.length; i++) {
            taskSummary.append("- ").append(currentTasks[i].getTopic())
                    .append(" (").append(currentTasks[i].getMinutes()).append(" min, ")
                    .append(currentTasks[i].getPriority()).append(")\n");
        }
        String prompt = "You are a university study coach.\n"
                + "Exam: " + goal.getSubject() + " in " + daysUntil(goal.getExamDate()) + " days (" + goal.getExamDate() + ").\n"
                + "Daily study time: " + goal.getDailyMinutes() + " minutes.\n"
                + "Unresolved mistakes in notebook: " + unresolvedMistakes + ".\n"
                + "Today's scheduled blocks:\n" + taskSummary
                + "\nGive 3 short, practical study tips (3-4 sentences total) tailored to this schedule. "
                + "Use plain text only: no markdown, no bullet symbols, no emoji.";
        return TutorManager.cleanReadableText(ai.ask(prompt));
    }

    /* ---------- internal helpers ---------- */

    private void removeTasksForExamOnDate(String userId, String examId, String date) {
        int write = 0;
        for (int i = 0; i < taskCount; i++) {
            boolean drop = tasks[i].getUserId().equals(userId)
                    && tasks[i].getExamId().equals(examId)
                    && tasks[i].getPlannedDate().equals(date);
            if (!drop) {
                tasks[write] = tasks[i];
                write++;
            }
        }
        for (int i = write; i < taskCount; i++) {
            tasks[i] = null;
        }
        taskCount = write;
        saveTasks();
    }

    private void removeAllTasksForExam(String userId, String examId) {
        int write = 0;
        for (int i = 0; i < taskCount; i++) {
            boolean drop = tasks[i].getUserId().equals(userId)
                    && tasks[i].getExamId().equals(examId);
            if (!drop) {
                tasks[write] = tasks[i];
                write++;
            }
        }
        for (int i = write; i < taskCount; i++) {
            tasks[i] = null;
        }
        taskCount = write;
        saveTasks();
    }

    private boolean containsIgnoreCase(String[] list, int count, String target) {
        for (int i = 0; i < count; i++) {
            if (list[i].equalsIgnoreCase(target)) {
                return true;
            }
        }
        return false;
    }

    /** True when a topic shares a meaningful keyword (3+ letters) with the exam subject. */
    private boolean topicMatchesSubject(String topic, String subject) {
        if (topic == null || subject == null) {
            return false;
        }
        String tLow = topic.toLowerCase();
        String sLow = subject.toLowerCase();
        if (tLow.contains(sLow) || sLow.contains(tLow)) {
            return true;
        }
        String[] words = sLow.split("[^a-z0-9]+");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.length() >= 3
                    && !w.equals("the") && !w.equals("and") && !w.equals("for")
                    && !w.equals("exam") && !w.equals("final") && !w.equals("test")
                    && !w.equals("quiz") && !w.equals("study") && !w.equals("chapter")) {
                if (tLow.contains(w)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Count unresolved mistakes whose topic matches this exam subject or selected syllabus topics. */
    private int countRelevantMistakes(String userId, String subject,
                                      String[] candTopics, int candCount, MistakeManager mistakes) {
        if (mistakes == null) {
            return 0;
        }
        studyquiz.model.Mistake[] open = mistakes.mistakesOf(userId, "", false);
        int count = 0;
        for (int i = 0; i < open.length; i++) {
            String mt = open[i].getTopic();
            boolean match = topicMatchesSubject(mt, subject);
            for (int j = 0; !match && j < candCount; j++) {
                if (topicMatchesSubject(mt, candTopics[j])) {
                    match = true;
                }
            }
            if (match) {
                count++;
            }
        }
        return count;
    }

    private int findTopicRow(String[][] mastery, String topic) {
        for (int i = 0; i < mastery.length; i++) {
            if (mastery[i][0].equalsIgnoreCase(topic)) {
                return i;
            }
        }
        return -1;
    }

    private int weightForAccuracy(double accuracy) {
        if (accuracy < 55) { return 3; }
        if (accuracy < 75) { return 2; }
        return 1;
    }

    private String priorityForAccuracy(double accuracy) {
        if (accuracy < 55) { return "HIGH"; }
        if (accuracy < 75) { return "MEDIUM"; }
        return "LOW";
    }
}
