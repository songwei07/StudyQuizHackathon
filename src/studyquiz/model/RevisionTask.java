package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * RevisionTask.java
 * One scheduled study block inside Today's Revision Plan (data/revision_tasks.txt).
 *
 * File format (one task per line, |-separated):
 *   taskId|userId|examId|topic|minutes|priority|reason|done|plannedDate
 */
public class RevisionTask {

    private final String taskId;
    private final String userId;
    private final String examId;
    private final String topic;
    private final int minutes;
    private final String priority;    // HIGH (weak), MEDIUM (average/mistakes), LOW (review)
    private final String reason;
    private final boolean done;
    private final String plannedDate; // YYYY-MM-DD

    public RevisionTask(String taskId, String userId, String examId, String topic,
                        int minutes, String priority, String reason,
                        boolean done, String plannedDate) {
        this.taskId = taskId;
        this.userId = userId;
        this.examId = examId;
        this.topic = topic;
        this.minutes = minutes;
        this.priority = priority;
        this.reason = reason;
        this.done = done;
        this.plannedDate = plannedDate;
    }

    public String getTaskId() { return taskId; }
    public String getUserId() { return userId; }
    public String getExamId() { return examId; }
    public String getTopic() { return topic; }
    public int getMinutes() { return minutes; }
    public String getPriority() { return priority; }
    public String getReason() { return reason; }
    public boolean isDone() { return done; }
    public String getPlannedDate() { return plannedDate; }

    public RevisionTask withDone(boolean newDone) {
        return new RevisionTask(taskId, userId, examId, topic, minutes,
                priority, reason, newDone, plannedDate);
    }

    public RevisionTask withUserId(String newUserId) {
        return new RevisionTask(taskId, newUserId, examId, topic, minutes,
                priority, reason, done, plannedDate);
    }

    /** Format as one |-separated line for data/revision_tasks.txt. */
    public String toLine() {
        return taskId + "|" + userId + "|" + examId + "|"
                + FileStore.saveValue(topic) + "|"
                + minutes + "|"
                + FileStore.saveValue(priority) + "|"
                + FileStore.saveValue(reason) + "|"
                + (done ? "1" : "0") + "|"
                + plannedDate;
    }

    /** Parse one line from data/revision_tasks.txt, or null if malformed. */
    public static RevisionTask fromLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return null;
        }
        String[] parts = line.split("\\|", -1);
        if (parts.length < 9) {
            return null;
        }
        try {
            int mins = Integer.parseInt(parts[4].trim());
            boolean isDone = "1".equals(parts[7].trim()) || "true".equalsIgnoreCase(parts[7].trim());
            return new RevisionTask(
                    parts[0].trim(),
                    parts[1].trim(),
                    parts[2].trim(),
                    FileStore.loadValue(parts[3]),
                    mins,
                    FileStore.loadValue(parts[5]),
                    FileStore.loadValue(parts[6]),
                    isDone,
                    parts[8].trim()
            );
        } catch (NumberFormatException error) {
            return null;
        }
    }
}
