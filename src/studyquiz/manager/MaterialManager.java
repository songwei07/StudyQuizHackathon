package studyquiz.manager;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.InflaterInputStream;

import studyquiz.ai.AIHelper;
import studyquiz.ai.AIServiceException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.exceptions.UnsupportedFileException;
import studyquiz.model.StudyMaterial;
import studyquiz.util.FileStore;
import studyquiz.util.Json;

/**
 * MaterialManager.java
 * Handles uploaded study materials: stores them in a plain array with a
 * counter, extracts the text from PDF / PPTX / TXT files, and saves the
 * extracted text into its own .txt file in the data folder.
 *
 * File format (data/materials.txt), one material per line:
 *   materialId|userId|fileName|kind|characters|uploadedAt|textFile
 * The extracted text itself is stored in data/material_<id>.txt.
 */
public class MaterialManager {

    private static final int MAX_MATERIALS = 500;

    /** Hard cap on decompressed bytes from a single ZIP/PDF stream (prevents zip/deflate bombs). */
    private static final int MAX_DECOMPRESSED_BYTES = 2 * 1024 * 1024;

    /** Material array + counter (STRICT assignment rule). */
    private StudyMaterial[] materials;
    private int materialCount;

    public MaterialManager() {
        this.materials = new StudyMaterial[MAX_MATERIALS];
        this.materialCount = 0;
        load();
    }

    private void load() {
        String[] lines = FileStore.readLines("materials.txt");
        for (int i = 0; i < lines.length && materialCount < MAX_MATERIALS; i++) {
            StudyMaterial material = StudyMaterial.fromLine(lines[i]);
            if (material != null) {
                materials[materialCount] = material;
                materialCount++;
            }
        }
    }

    private void save() {
        String[] lines = new String[materialCount];
        for (int i = 0; i < materialCount; i++) {
            lines[i] = materials[i].toLine();
        }
        FileStore.writeLines("materials.txt", lines);
    }

    /** Find a material by id (loop search). */
    public synchronized StudyMaterial findById(String materialId) {
        if (materialId == null) {
            return null;
        }
        for (int i = 0; i < materialCount; i++) {
            if (materials[i].getMaterialId().equals(materialId)) {
                return materials[i];
            }
        }
        return null;
    }

    /** This user's materials, newest first, as a fresh array. */
    public synchronized StudyMaterial[] materialsOf(String userId) {
        int count = 0;
        for (int i = 0; i < materialCount; i++) {
            if (materials[i].getUserId().equals(userId)) {
                count++;
            }
        }
        StudyMaterial[] result = new StudyMaterial[count];
        int index = 0;
        // newest first: walk backwards
        for (int i = materialCount - 1; i >= 0; i--) {
            if (materials[i].getUserId().equals(userId)) {
                result[index] = materials[i];
                index++;
            }
        }
        return result;
    }

    /** Read the stored text of a material. */
    public String textOf(StudyMaterial material) {
        return FileStore.readText(material.getTextFile());
    }

    /** Strip directory paths and control characters from an uploaded filename. */
    private String sanitizeFileName(String rawName) {
        if (rawName == null) {
            return "";
        }
        String name = rawName.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c >= 32 && c != 127) {
                clean.append(c);
            }
        }
        String trimmed = clean.toString().trim();
        return trimmed.length() > 140 ? trimmed.substring(trimmed.length() - 140) : trimmed;
    }

    /**
     * Store an uploaded file: extract its text and register the material.
     * kind is decided from the file name. Throws UnsupportedFileException
     * for wrong file types and InvalidInputException for empty/oversized
     * or unreadable files.
     */
    public synchronized StudyMaterial store(String userId, String fileName, byte[] bytes)
            throws UnsupportedFileException, InvalidInputException {
        String safeFileName = sanitizeFileName(fileName);
        String kind = kindOf(safeFileName);
        if (kind == null) {
            throw new UnsupportedFileException(
                    "Unsupported file type. Upload a PDF, PPTX or TXT file.");
        }
        if (bytes == null || bytes.length == 0) {
            throw new InvalidInputException("The uploaded file is empty.");
        }
        if (bytes.length > 5 * 1024 * 1024) {
            throw new InvalidInputException("That file is larger than 5 MB.");
        }

        String text = extractText(kind, bytes);
        if (text == null || text.trim().isEmpty()) {
            throw new InvalidInputException(
                    "No readable text found in this file (scanned PDFs cannot be read).");
        }
        // Keep the extracted text to a sensible size.
        if (text.length() > 60000) {
            text = text.substring(0, 60000);
        }

        String materialId = "M" + System.currentTimeMillis() % 100000000;
        while (findById(materialId) != null) {
            materialId = materialId + "0";
        }
        String textFile = "material_" + materialId + ".txt";
        try {
            FileStore.writeText(textFile, text);
        } catch (studyquiz.exceptions.DataFileException error) {
            // The upload still succeeds in memory; only the saved copy failed.
            System.out.println("Warning: " + error.getMessage());
        }

        StudyMaterial material = new StudyMaterial(materialId, userId, safeFileName, kind,
                text.length(), FileStore.timestamp(), textFile);
        if (materialCount < MAX_MATERIALS) {
            materials[materialCount] = material;
            materialCount++;
            save();
        }
        return material;
    }

    /** PDF, PPTX or TXT based on the file extension; null otherwise. */
    private String kindOf(String fileName) {
        if (fileName == null) {
            return null;
        }
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return "PDF";
        }
        if (lower.endsWith(".pptx")) {
            return "PPTX";
        }
        if (lower.endsWith(".txt")) {
            return "TXT";
        }
        return null;
    }

    /**
     * Extract the text from the file bytes.
     * TXT is read as-is. PPTX is a ZIP: slide XML files contain the text
     * between <a:t> and </a:t> tags. PDF text streams are compressed with
     * the "deflate" method; we inflate the streams and read the text
     * showing operators. Both use only the Java standard library.
     */
    private String extractText(String kind, byte[] bytes) {
        if (kind.equals("TXT")) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        if (kind.equals("PPTX")) {
            return extractPptxText(bytes);
        }
        return extractPdfText(bytes);
    }

    /** Pull every <a:t>value</a:t> out of the PPTX (a ZIP of XML files). */
    private String extractPptxText(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        int remainingBudget = MAX_DECOMPRESSED_BYTES;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null && remainingBudget > 0) {
                String name = entry.getName();
                if (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) {
                    String xml = readStreamText(zip, remainingBudget);
                    remainingBudget -= xml.length();
                    collectBetween(xml, "<a:t>", "</a:t>", text);
                    text.append('\n');
                }
            }
        } catch (IOException error) {
            return "";
        }
        return cleanSlideText(text.toString());
    }

    /**
     * Clean the raw slide text: drop the repeated lecturer footer that
     * PowerPoint slides often carry on every slide (a name/label followed
     * by the slide number), collapse runs of spaces and blank lines, and
     * unescape the XML entities (&amp; etc). Plain String methods only.
     */
    private String cleanSlideText(String raw) {
        // Unescape the common XML entities first.
        String text = raw.replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'");

        // One slide per line: remove the repeated footer (letters, dots,
        // slashes, spaces) ending in a slide number at the START of a line.
        String[] lines = text.split("\n");
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].replaceAll("\\s+", " ").trim();
            if (line.isEmpty()) {
                continue;
            }
            // strip a leading footer like "MOHD. YAMANI IDRIS/ NOORZAILY ... 12 "
            line = line.replaceFirst("^([A-Z][A-Z./' ]{6,}?\\d{1,3}\\s+)+", "");
            if (line.isEmpty()) {
                continue;
            }
            cleaned.append(line).append('\n');
        }
        return cleaned.toString();
    }

    /** Read a stream as UTF-8 text up to maxBytes (prevents zip/deflate bombs). */
    private String readStreamText(InputStream stream, int maxBytes) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int read;
        while (total < maxBytes
                && (read = stream.read(buffer, 0, Math.min(buffer.length, maxBytes - total))) >= 0) {
            out.write(buffer, 0, read);
            total += read;
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    /** Collect every occurrence of start...end into the builder. */
    private void collectBetween(String source, String start, String end,
                                StringBuilder output) {
        int from = 0;
        while (true) {
            int begin = source.indexOf(start, from);
            if (begin < 0) {
                break;
            }
            int stop = source.indexOf(end, begin + start.length());
            if (stop < 0) {
                break;
            }
            output.append(source, begin + start.length(), stop).append(' ');
            from = stop + end.length();
        }
    }

    /**
     * Very small PDF text extractor: finds every stream object, tries to
     * inflate it, and keeps the text between parentheses (PDF text showing
     * operators). Good enough for lecture notes and slides exported to PDF.
     */
    private String extractPdfText(byte[] bytes) {
        String raw = new String(bytes, StandardCharsets.ISO_8859_1);
        StringBuilder text = new StringBuilder();
        int from = 0;
        while (true) {
            int begin = raw.indexOf("stream", from);
            if (begin < 0) {
                break;
            }
            int dataStart = begin + "stream".length();
            if (dataStart < raw.length() && raw.charAt(dataStart) == '\r') {
                dataStart++;
            }
            if (dataStart < raw.length() && raw.charAt(dataStart) == '\n') {
                dataStart++;
            }
            int stop = raw.indexOf("endstream", dataStart);
            if (stop < 0) {
                break;
            }
            String chunk = inflate(raw.substring(dataStart, stop));
            if (chunk != null) {
                collectParentheses(chunk, text);
            }
            from = stop + "endstream".length();
        }
        return text.toString();
    }

    /** Try to decompress a stream chunk; returns null when not deflated. */
    private String inflate(String compressed) {
        byte[] data = compressed.getBytes(StandardCharsets.ISO_8859_1);
        try (InflaterInputStream inflater = new InflaterInputStream(
                new ByteArrayInputStream(data))) {
            return readStreamText(inflater, MAX_DECOMPRESSED_BYTES);
        } catch (Exception error) {
            return null;
        }
    }

    /** Collect text inside parentheses (PDF text strings). */
    private void collectParentheses(String source, StringBuilder output) {
        for (int i = 0; i < source.length(); i++) {
            if (source.charAt(i) == '(') {
                int j = i + 1;
                while (j < source.length() && source.charAt(j) != ')') {
                    j++;
                }
                if (j < source.length()) {
                    output.append(source, i + 1, j).append(' ');
                    i = j;
                }
            }
        }
    }

    /**
     * Ask the AI for the key concepts of a material and build YouTube
     * search links. Throws AIServiceException when AI is unavailable;
     * the caller shows a fallback message and the quiz still works.
     */
    public String[][] videoSuggestions(AIHelper ai, StudyMaterial material)
            throws AIServiceException {
        String topic = material.suggestedTopic();
        String text = textOf(material);
        String excerpt = text.length() > 6000 ? text.substring(0, 6000) : text;

        String prompt = "Study material topic: " + topic + "\n"
                + "Study material content:\n" + excerpt + "\n\n"
                + "List the 5 most important concepts a student should watch "
                + "videos about to understand this material. Answer with exactly 5 lines, "
                + "each line in this format:\n"
                + "concept | why it helps | youtube search phrase\n"
                + "No numbering, no extra text.";

        String reply = ai.ask(prompt);

        // Parse the reply lines into concepts, then resolve each concept
        // to a REAL YouTube video (id, title, thumbnail) via YouTubeSearch,
        // so every card opens an actual video, not a search page.
        String[] lines = reply.split("\n");
        String[][] suggestions = new String[5][];
        int count = 0;
        for (int i = 0; i < lines.length && count < 5; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\|");
            if (parts.length < 2) {
                continue;
            }
            String concept = parts[0].trim();
            String why = parts[1].trim();
            String query = parts.length >= 3 ? parts[2].trim() : concept + " tutorial";

            studyquiz.util.YouTubeSearch.Video video =
                    studyquiz.util.YouTubeSearch.firstResult(query);
            if (video == null) {
                continue; // no real video found: skip instead of a dead link
            }
            suggestions[count] = new String[] {
                    concept, why, video.title, video.watchUrl(),
                    video.thumbnailUrl(), video.channel
            };
            count++;
        }
        if (count == 0) {
            throw new AIServiceException("No videos could be found for this material.");
        }
        String[][] exact = new String[count][];
        for (int i = 0; i < count; i++) {
            exact[i] = suggestions[i];
        }
        return exact;
    }

    /** Leftover JSON helper usage kept minimal (Json import used by callers). */
    static String safeText(String value) {
        return value == null ? "" : Json.escape(value);
    }

    /**
     * Learning video suggestions for ANY topic, without needing the AI
     * service: Java builds a YouTube SEARCH url from each phrase with
     * URLEncoder, so no dead AI-invented video links are ever shown
     * (assignment rule: search links, not invented URLs).
     * Returns rows of [concept, why, query, searchUrl] in a plain
     * 2D String array (no collections).
     */
    public String[][] topicVideoSuggestions(String topic) {
        String clean = topic == null ? "" : topic.trim();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Please enter a topic first.");
        }

        // Search YouTube for the topic (and a tutorial variant when the
        // plain topic finds nothing) and return the real videos:
        // rows of [concept, why, title, watchUrl, thumbnailUrl, channel]
        studyquiz.util.YouTubeSearch.Video[] videos =
                studyquiz.util.YouTubeSearch.search(clean + " tutorial");
        if (videos.length == 0) {
            videos = studyquiz.util.YouTubeSearch.search(clean + " explained");
        }

        String[][] suggestions = new String[videos.length][];
        for (int i = 0; i < videos.length; i++) {
            suggestions[i] = new String[] {
                    clean,
                    "A video about this topic.",
                    videos[i].title,
                    videos[i].watchUrl(),
                    videos[i].thumbnailUrl(),
                    videos[i].channel
            };
        }
        return suggestions;
    }

}
