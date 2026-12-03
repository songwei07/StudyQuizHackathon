package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * ExamGoal.java
 * One upcoming exam entered by a student for the Personalized AI Revision Planner.
 * Stored in data/exams.txt (one record per line, |-separated):
 *   examId|userId|subject|examDate|dailyMinutes|topicsCsv|createdAt
 */
public class ExamGoal {

    private final String examId;
    private final String userId;
    private final String subject;
    private final String examDate;      // YYYY-MM-DD
    private final int dailyMinutes;     // 30..480 minutes per day
    private final String topicsCsv;     // optional comma-separated syllabus topics
    private final String createdAt;

    public ExamGoal(String examId, String userId, String subject, String examDate,
                    int dailyMinutes, String topicsCsv, String createdAt) {
        this.examId = examId;
        this.userId = userId;
        this.subject = subject;
        this.examDate = examDate;
        this.dailyMinutes = dailyMinutes;
        this.topicsCsv = topicsCsv == null ? "" : topicsCsv;
        this.createdAt = createdAt;
    }

    public String getExamId() { return examId; }
    public String getUserId() { return userId; }
    public String getSubject() { return subject; }
    public String getExamDate() { return examDate; }
    public int getDailyMinutes() { return dailyMinutes; }
    public String getTopicsCsv() { return topicsCsv; }
    public String getCreatedAt() { return createdAt; }

    public ExamGoal withUserId(String newUserId) {
        return new ExamGoal(examId, newUserId, subject, examDate, dailyMinutes, topicsCsv, createdAt);
    }

    /** Format as one |-separated line for data/exams.txt. */
    public String toLine() {
        return examId + "|" + userId + "|"
                + FileStore.saveValue(subject) + "|"
                + examDate + "|"
                + dailyMinutes + "|"
                + FileStore.saveValue(topicsCsv) + "|"
                + createdAt;
    }

    /** Parse one line from data/exams.txt, or null if malformed. */
    public static ExamGoal fromLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return null;
        }
        String[] parts = line.split("\\|", -1);
        if (parts.length < 7) {
            return null;
        }
        try {
            int mins = Integer.parseInt(parts[4].trim());
            return new ExamGoal(
                    parts[0].trim(),
                    parts[1].trim(),
                    FileStore.loadValue(parts[2]),
                    parts[3].trim(),
                    mins,
                    FileStore.loadValue(parts[5]),
                    parts[6].trim()
            );
        } catch (NumberFormatException error) {
            return null;
        }
    }
}
