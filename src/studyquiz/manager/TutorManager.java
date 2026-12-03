package studyquiz.manager;

import studyquiz.ai.AIHelper;
import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.model.StudyMaterial;

/**
 * TutorManager.java
 * AI Personal Tutor business logic. Every AI call goes strictly through
 * AIHelper.ask(String prompt) (single gateway rule), which also logs every
 * reply to data/ai_log.txt and throws AIServiceException on failure.
 *
 * Unlike a generic chatbot, the tutor automatically grounds its prompt in:
 *   1. The student's selected uploaded study material (if chosen)
 *   2. The student's weak topics from Knowledge Gap Tracker (ProgressManager)
 *   3. Teaching mode: "HINT" (guided hint + check question) or "EXPLAIN"
 *      (step-by-step explanation + simple example + check question)
 */
public class TutorManager {

    private final AIHelper ai;
    private final MaterialManager materials;
    private final ProgressManager progress;
    private final MistakeManager mistakes;

    public TutorManager(AIHelper ai, MaterialManager materials,
                        ProgressManager progress, MistakeManager mistakes) {
        this.ai = ai;
        this.materials = materials;
        this.progress = progress;
        this.mistakes = mistakes;
    }

    /**
     * Ask the AI Personal Tutor a question.
     * mode: "HINT" (nudge without giving away the full answer) or "EXPLAIN" (full walkthrough).
     * Returns [replyText, contextUsedLabel].
     */
    public String[] askTutor(String userId, String question, String topic,
                             String materialId, String mode)
            throws InvalidInputException, AIServiceException {
        String cleanQuestion = question == null ? "" : question.trim();
        if (cleanQuestion.isEmpty()) {
            throw new InvalidInputException("Please enter a question for the AI tutor.");
        }
        if (cleanQuestion.length() > 1000) {
            cleanQuestion = cleanQuestion.substring(0, 1000);
        }
        boolean hintMode = "HINT".equalsIgnoreCase(mode);
        String cleanTopic = topic == null ? "" : topic.trim();

        // 1. Optional uploaded study material context
        String materialExcerpt = "";
        String contextLabel = "General study mode";
        if (materialId != null && !materialId.trim().isEmpty()) {
            StudyMaterial mat = materials.findById(materialId.trim());
            if (mat != null) {
                String owner = mat.getUserId();
                if (owner == null || owner.isEmpty() || owner.equals(userId)) {
                    String full = materials.textOf(mat);
                    if (full != null && !full.trim().isEmpty()) {
                        materialExcerpt = full.length() > 4500 ? full.substring(0, 4500) : full;
                        contextLabel = "Grounded in " + mat.getFileName();
                    }
                }
            }
        }

        // 2. Pull student's weak topics from Knowledge Gap Tracker
        String[][] mastery = progress.topicMastery(userId, mistakes);
        StringBuilder weakSummary = new StringBuilder();
        for (int i = 0; i < mastery.length && i < 3; i++) {
            double acc = Double.parseDouble(mastery[i][1]);
            if (acc < 75) {
                if (weakSummary.length() > 0) {
                    weakSummary.append(", ");
                }
                weakSummary.append(mastery[i][0]).append(" (").append(Math.round(acc)).append("%)");
            }
        }

        // 3. Build tutor prompt
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are StudyMate, a patient university personal tutor.\n");
        if (!cleanTopic.isEmpty()) {
            prompt.append("Focus topic: ").append(cleanTopic).append("\n");
        }
        if (weakSummary.length() > 0) {
            prompt.append("Student's current weak areas from quiz history: ")
                    .append(weakSummary).append(". Keep explanations extra clear on these.\n");
        }
        if (!materialExcerpt.isEmpty()) {
            prompt.append("Use the student's uploaded lecture notes below as your primary reference:\n")
                    .append(materialExcerpt).append("\n---\n");
        }
        if (hintMode) {
            prompt.append("TEACHING MODE: HINT ONLY.\n")
                    .append("Do NOT reveal the final answer directly. Give 2-3 clear guiding hints, "
                            + "explain the core idea in plain language, and end with 1 short check question "
                            + "so the student can work out the answer themselves.\n");
        } else {
            prompt.append("TEACHING MODE: STEP-BY-STEP EXPLANATION.\n")
                    .append("Explain the concept in simple, beginner-friendly language using short steps "
                            + "and one concrete example. End with 1 short quick-check question to test understanding.\n");
        }
        prompt.append("Formatting rule: Use clean plain text with short paragraphs (no markdown asterisks, no LaTeX, no emoji).\n\n");
        prompt.append("Student question: ").append(cleanQuestion);

        String reply = ai.ask(prompt.toString());
        if (reply == null || reply.trim().isEmpty()) {
            throw new AIServiceException("The AI tutor returned an empty response. Please try again.");
        }
        return new String[] { reply.trim(), contextLabel };
    }
}
