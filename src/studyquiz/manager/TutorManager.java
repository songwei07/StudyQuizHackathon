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

    /** Backwards-compatible overload (single turn, no prior history). */
    public String[] askTutor(String userId, String question, String topic,
                             String materialId, String mode)
            throws InvalidInputException, AIServiceException {
        return askTutor(userId, question, topic, materialId, mode, "");
    }

    /**
     * Interactive multi-turn AI Personal Tutor.
     * mode: "HINT" (guided hints before answer) or "EXPLAIN" (bite-sized teaching + check question).
     * history: compact recent conversation transcript so the tutor evaluates the student's replies.
     * Returns [replyText, contextUsedLabel].
     */
    public String[] askTutor(String userId, String question, String topic,
                             String materialId, String mode, String history)
            throws InvalidInputException, AIServiceException {
        String cleanQuestion = question == null ? "" : question.trim();
        if (cleanQuestion.isEmpty()) {
            throw new InvalidInputException("Please enter a message or question for the AI tutor.");
        }
        if (cleanQuestion.length() > 1000) {
            cleanQuestion = cleanQuestion.substring(0, 1000);
        }
        boolean hintMode = "HINT".equalsIgnoreCase(mode);
        String cleanTopic = topic == null ? "" : topic.trim();
        String cleanHistory = history == null ? "" : history.trim();
        if (cleanHistory.length() > 2600) {
            cleanHistory = cleanHistory.substring(cleanHistory.length() - 2600);
        }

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

        // 3. Build interactive conversational tutor prompt (NOT a long monologue/script!)
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are StudyMate, an interactive 1-on-1 university tutor having a real back-and-forth chat with a student.\n");
        prompt.append("INTERACTION RULES (VERY IMPORTANT):\n");
        prompt.append("- Do NOT write a long lecture script or essay. Keep each reply short and conversational (about 4 to 7 short lines).\n");
        prompt.append("- If the student is answering your previous check question, FIRST tell them clearly if they got it right or gently guide them if they missed a part.\n");
        prompt.append("- Teach ONE bite-sized concept or step at a time with one tiny concrete example if helpful.\n");
        prompt.append("- ALWAYS end by asking the student ONE short interactive question (or checking if they want to try a quick problem) so they actively participate.\n");
        prompt.append("- If showing code, put each statement on its own line (row by row).\n");
        prompt.append("- For math, use clean Unicode symbols like x², √x, π, θ, ≤, ≥, ≠, ×, ÷, ± instead of LaTeX.\n");
        prompt.append("- NEVER use markdown symbols like #, ##, ###, *, **, _, backticks, or ---.\n");

        if (!cleanTopic.isEmpty()) {
            prompt.append("Current topic: ").append(cleanTopic).append("\n");
        }
        if (weakSummary.length() > 0) {
            prompt.append("Student's weak areas from quiz history: ")
                    .append(weakSummary).append(".\n");
        }
        if (!materialExcerpt.isEmpty()) {
            prompt.append("Student's uploaded lecture notes (use as primary reference):\n")
                    .append(materialExcerpt).append("\n---\n");
        }
        if (hintMode) {
            prompt.append("TEACHING MODE: HINT FIRST. Give a short guiding hint without spoiling the full answer, then ask a tiny follow-up question so the student discovers the answer.\n");
        } else {
            prompt.append("TEACHING MODE: GUIDED EXPLANATION. Explain one small step clearly with a tiny example, then ask one short check question before moving on.\n");
        }
        if (!cleanHistory.isEmpty()) {
            prompt.append("\nRecent chat history:\n").append(cleanHistory).append("\n");
        }
        prompt.append("\nStudent's latest message: ").append(cleanQuestion);

        String reply = ai.ask(prompt.toString());
        if (reply == null || reply.trim().isEmpty()) {
            throw new AIServiceException("The AI tutor returned an empty response. Please try again.");
        }
        return new String[] { cleanReadableText(reply), contextLabel };
    }

    /**
     * Strip raw markdown clutter (### headings, **bold**, backticks, --- rules,
     * leading * bullets) using basic String loops so tutor replies always read
     * cleanly like human notes even if the AI ignores prompt rules.
     */
    public static String cleanReadableText(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder();
        int blankRun = 0;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            // Skip pure divider lines like --- or === or ***
            if (line.matches("[-=*_]{3,}")) {
                continue;
            }
            // Strip leading markdown heading hashes (e.g. "### Title" -> "Title")
            while (line.startsWith("#")) {
                line = line.substring(1).trim();
            }
            // Strip leading quote markers ("> ")
            while (line.startsWith(">")) {
                line = line.substring(1).trim();
            }
            // Convert markdown bullet markers ("* item" or "- item") into clean "• item"
            if (line.startsWith("* ") || line.startsWith("- ")) {
                line = "- " + line.substring(2).trim();
            }
            // Remove inline markdown punctuation (**bold**, __bold__, `code`, *italic*)
            line = line.replace("**", "")
                    .replace("__", "")
                    .replace("```", "")
                    .replace("`", "");
            // Strip leftover single asterisks used for emphasis while keeping math like "2 * 3"
            line = line.replaceAll("(?<=^|\\s)\\*([^\\s*][^*]*?)\\*(?=\\s|[.,!?;:]|$)", "$1");

            if (line.isEmpty()) {
                blankRun++;
                if (blankRun <= 1 && out.length() > 0) {
                    out.append('\n');
                }
            } else {
                blankRun = 0;
                if (out.length() > 0) {
                    out.append('\n');
                }
                out.append(line);
            }
        }
        return out.toString().trim();
    }
}
