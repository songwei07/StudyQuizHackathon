package studyquiz.util;

import studyquiz.exceptions.DataFileException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * FileStore.java
 * Small helper for reading and writing the application's text files.
 * Every .txt file used by StudyQuiz is stored as UTF-8 text, one record
 * per line, fields separated by the | (pipe) character. The pipe never
 * appears in user data because it is stripped when saving (see saveLine).
 *
 * File formats are documented in README.md.
 */
public final class FileStore {

    /** The folder that holds all data files, relative to where the app was started. */
    public static final String DATA_DIR = "data";

    /** Field separator used in all record files. */
    public static final String SEP = "|";

    /** Shared lock so concurrent HTTP threads never interleave file reads and writes. */
    private static final Object IO_LOCK = new Object();

    /** Placeholder written instead of a literal pipe inside a saved field. */
    private static final String PIPE_TOKEN = "/P/";

    /** Placeholder written instead of a literal semicolon inside a saved field. */
    private static final String SEMI_TOKEN = "/S/";

    /**
     * Make a value safe for one |-separated record line: literal pipes
     * become /P/, semicolons become /S/, newlines become spaces. Without
     * this a user typing "|" in their name would split the record into
     * extra fields and corrupt the data file. loadValue reverses it.
     * A literal "/P/" or "/S/" typed by a user is escaped first ("//P/")
     * so it can never be confused with the placeholder.
     */
    public static String saveValue(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(PIPE_TOKEN, "/" + PIPE_TOKEN)
                .replace(SEMI_TOKEN, "/" + SEMI_TOKEN)
                .replace("|", PIPE_TOKEN)
                .replace(";", SEMI_TOKEN)
                .replace("\n", " ")
                .replace("\r", " ");
    }

    /**
     * Reverse saveValue in a single left-to-right pass so escaped literals
     * ("//P/" -> "/P/", "//S/" -> "/S/") are not re-decoded as separators.
     */
    public static String loadValue(String value) {
        if (value == null) {
            return "";
        }
        String escapedPipe = "/" + PIPE_TOKEN;
        String escapedSemi = "/" + SEMI_TOKEN;
        StringBuilder out = new StringBuilder(value.length());
        int i = 0;
        while (i < value.length()) {
            if (value.startsWith(escapedPipe, i)) {
                out.append(PIPE_TOKEN);
                i += escapedPipe.length();
            } else if (value.startsWith(escapedSemi, i)) {
                out.append(SEMI_TOKEN);
                i += escapedSemi.length();
            } else if (value.startsWith(PIPE_TOKEN, i)) {
                out.append('|');
                i += PIPE_TOKEN.length();
            } else if (value.startsWith(SEMI_TOKEN, i)) {
                out.append(';');
                i += SEMI_TOKEN.length();
            } else {
                out.append(value.charAt(i));
                i++;
            }
        }
        return out.toString();
    }

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private FileStore() {
        // Utility class - no objects needed.
    }

    /** Return the current timestamp in the standard file format. */
    public static String timestamp() {
        return LocalDateTime.now().format(STAMP);
    }

    /** Today's date only, e.g. "2026-11-26" (used for daily goals). */
    public static String today() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
    }

    /** Make sure the data directory exists before reading or writing. */
    private static File dataFile(String fileName) throws IOException {
        File folder = new File(DATA_DIR);
        if (!folder.exists()) {
            folder.mkdirs();
        }
        return new File(folder, fileName);
    }

    /**
     * Read all lines of a data file into a plain String array (exact size).
     * Returns an empty array when the file does not exist yet (first run)
     * instead of crashing.
     */
    public static String[] readLines(String fileName) {
        synchronized (IO_LOCK) {
            try {
                File file = dataFile(fileName);
                if (!file.exists()) {
                    return new String[0];
                }
                // First pass: count non-empty lines. Second pass: fill the array.
                int count = 0;
                try (BufferedReader counter = new BufferedReader(
                        new FileReader(file, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = counter.readLine()) != null) {
                        if (!line.trim().isEmpty()) {
                            count++;
                        }
                    }
                }
                String[] lines = new String[count];
                int index = 0;
                try (BufferedReader reader = new BufferedReader(
                        new FileReader(file, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.trim().isEmpty()) {
                            lines[index] = line;
                            index++;
                        }
                    }
                }
                return lines;
            } catch (IOException error) {
                // A broken read must not crash the app; the caller works with
                // whatever data could be loaded (possibly none).
                System.err.println("Could not read " + fileName + ": " + error.getMessage());
                return new String[0];
            }
        }
    }

    /**
     * Replace the whole content of a data file with the given lines
     * (a plain String array, exact size).
     */
    public static boolean writeLines(String fileName, String[] lines) {
        synchronized (IO_LOCK) {
            try {
                File file = dataFile(fileName);
                try (BufferedWriter writer = new BufferedWriter(
                        new FileWriter(file, StandardCharsets.UTF_8))) {
                    for (int i = 0; i < lines.length; i++) {
                        if (lines[i] != null && !lines[i].trim().isEmpty()) {
                            writer.write(lines[i]);
                            writer.newLine();
                        }
                    }
                }
                return true;
            } catch (IOException error) {
                // A broken save must not crash the app: the data stays in
                // memory, so the app keeps working until it is restarted.
                System.err.println("Could not write " + fileName + ": " + error.getMessage());
                return false;
            }
        }
    }

    /** Append one line to a file (creates the file when needed). */
    public static boolean appendLine(String fileName, String line) {
        synchronized (IO_LOCK) {
            try {
                File file = dataFile(fileName);
                try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8, true)) {
                    writer.write(line);
                    writer.write(System.lineSeparator());
                }
                return true;
            } catch (IOException error) {
                System.err.println("Could not append to " + fileName + ": " + error.getMessage());
                return false;
            }
        }
    }

    /** Read the whole file as one string (used for material text files). */
    public static String readText(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException error) {
            return "";
        }
    }

    /** Read the whole file as one string by data-file name. */
    public static String readText(String fileName) {
        try {
            return readText(Paths.get(DATA_DIR, fileName));
        } catch (Exception error) {
            return "";
        }
    }

    /** Write one whole text file inside the data folder (used for material text and reports).
     *  Throws DataFileException when the file cannot be written. */
    public static boolean writeText(String fileName, String content) throws DataFileException {
        try {
            File file = dataFile(fileName);
            Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException error) {
            throw new DataFileException(
                    "Could not write the data file " + fileName + ".", error);
        }
    }

    /** Join fields with the record separator, stripping any pipes from the values. */
    public static String record(String... fields) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            String safe = fields[i] == null ? "" : fields[i].replace(SEP, " ").replace('\n', ' ');
            line.append(safe.trim());
            if (i < fields.length - 1) {
                line.append(SEP);
            }
        }
        return line.toString();
    }
}
