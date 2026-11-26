package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * StudyMaterial.java
 * One uploaded study file (PDF, PPTX or TXT). Java extracts the text,
 * stores it in its own .txt file, and the AI later writes questions
 * from that text.
 */
public class StudyMaterial {

    private final String materialId;
    private final String userId;
    private final String fileName;
    private final String kind;        // "PDF", "PPTX" or "TXT"
    private final int characters;     // length of the extracted text
    private final String uploadedAt;  // timestamp string
    private final String textFile;    // name of the data/ file holding the text

    public StudyMaterial(String materialId, String userId, String fileName, String kind,
                         int characters, String uploadedAt, String textFile) {
        this.materialId = materialId;
        this.userId = userId;
        this.fileName = fileName;
        this.kind = kind;
        this.characters = characters;
        this.uploadedAt = uploadedAt;
        this.textFile = textFile;
    }

    public String getMaterialId() { return materialId; }
    public String getUserId() { return userId; }
    public String getFileName() { return fileName; }
    public String getKind() { return kind; }
    public int getCharacters() { return characters; }
    public String getUploadedAt() { return uploadedAt; }
    public String getTextFile() { return textFile; }

    /** First ~300 characters of the extracted text (for the preview box). */
    public String preview(String fullText) {
        if (fullText == null || fullText.isEmpty()) {
            return "";
        }
        String clean = fullText.replace('\n', ' ').trim();
        return clean.length() <= 300 ? clean : clean.substring(0, 300) + "...";
    }

    /** A topic name guessed from the file name, e.g. "lecture_3.txt" -> "lecture 3". */
    public String suggestedTopic() {
        String base = fileName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        String topic = base.replace('_', ' ').replace('-', ' ').trim();
        if (topic.length() > 60) {
            topic = topic.substring(0, 60);
        }
        return topic.isEmpty() ? "My study material" : topic;
    }

    /** One line for materials.txt (fileName is user-controlled and escaped). */
    public String toLine() {
        return materialId + "|" + FileStore.saveValue(userId) + "|"
                + FileStore.saveValue(fileName) + "|" + kind + "|" + characters + "|"
                + uploadedAt + "|" + textFile;
    }

    /** Rebuild a material from one line of materials.txt (unescaping saved values). */
    public static StudyMaterial fromLine(String line) {
        String[] f = line.split("\\|");
        if (f.length < 7) {
            return null;
        }
        try {
            return new StudyMaterial(FileStore.loadValue(f[0]), FileStore.loadValue(f[1]),
                    FileStore.loadValue(f[2]), f[3],
                    Integer.parseInt(f[4].trim()), f[5], f[6]);
        } catch (NumberFormatException error) {
            return null;
        }
    }
}
