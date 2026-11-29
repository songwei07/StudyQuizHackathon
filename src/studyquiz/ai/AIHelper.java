package studyquiz.ai;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import studyquiz.util.FileStore;
import studyquiz.util.Json;

/**
 * AIHelper.java
 * The ONE and ONLY class in the whole application that talks to the AI API.
 * Every AI request goes through ask(String prompt); no other class may
 * open a connection to the AI service.
 *
 * Requirements satisfied here:
 * - uses java.net.HttpURLConnection
 * - reads the API key from data/config.txt (never hardcoded, never in git)
 * - builds and parses JSON with basic String methods (no libraries)
 * - throws AIServiceException when the key is missing or the call fails,
 *   so callers can show a fallback message without crashing.
 * - every successful reply is logged to data/ai_log.txt (rule: AI replies
 *   that are shown to a user must be saved).
 */
public class AIHelper {

    /** Where the API key is stored (one line: key=<value> or just the key). */
    public static final String CONFIG_FILE = "config.txt";

    /** Where every successful AI reply is logged. */
    public static final String AI_LOG = "ai_log.txt";

    /**
     * Gemini base endpoint (free tier); the model name goes in the middle
     * and the API key is passed as a URL parameter.
     */
    private static final String BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    /**
     * Model fallback chain: ask() tries each in turn. The first is the
     * current flash model; the rest are alternates for when one is
     * overloaded (503) or retired for new keys (404).
     */
    private static final String[] MODELS = {
            "gemini-3.8-flash",
            "gemini-3.1-flash-lite",
            "gemini-flash-latest",
            "gemini-flash-lite-latest",
            "gemini-3-flash-preview"
    };

    /** Max characters of a material text sent to the AI (keeps requests small). */
    private static final int MAX_PROMPT_CHARS = 12000;

    /** Short timeout so the app never hangs when the internet is down. */
    private static final int TIMEOUT_MS = 30000;

    /** Pause between retry rounds (free-tier 503s clear within seconds). */
    private static final long RETRY_PAUSE_MS = 8000;

    /** The API key, loaded once from config.txt. */
    private final String apiKey;

    /** True when the last call failed; used to avoid hammering a dead service. */
    private boolean unavailable;

    /** Create the helper and load the API key from data/config.txt. */
    public AIHelper() {
        this.apiKey = loadApiKey();
        this.unavailable = false;
    }

    /** True when there is no usable API key. */
    public boolean hasApiKey() {
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    /**
     * Load the API key from data/config.txt.
     * Accepted formats (one line only):
     *   sk-...
     *   key=sk-...
     *   api_key=sk-...
     */
    private String loadApiKey() {
        try {
            Path path = Paths.get(FileStore.DATA_DIR, CONFIG_FILE);
            if (!Files.exists(path)) {
                return null;
            }
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int eq = trimmed.indexOf('=');
                String value = eq >= 0 ? trimmed.substring(eq + 1) : trimmed;
                return value.trim();
            }
        } catch (IOException error) {
            System.err.println("Could not read " + CONFIG_FILE + ": " + error.getMessage());
        }
        return null;
    }

    /**
     * Send one prompt to the AI and return its answer text.
     * Tries each model in the fallback chain in turn: when the busy one
     * is overloaded (503) or retired (404), the next is tried, and a
     * busy model is retried once after a short pause.
     * Throws AIServiceException when every model failed. Callers catch
     * it and show a fallback message - the app keeps running.
     */
    public String ask(String prompt) throws AIServiceException {
        if (!hasApiKey()) {
            throw new AIServiceException(
                    "No AI API key found. Put your key in data/config.txt (see README).");
        }
        if (unavailable) {
            // Recent call already failed; fail fast so the app stays responsive.
            throw new AIServiceException("The AI service is not available right now.");
        }

        String body = buildRequestBody(prompt);
        String lastProblem = null;

        // Round 1: every model once. Round 2: retry the busy ones once
        // after a pause (free-tier 503s often clear within seconds).
        for (int round = 0; round < 2; round++) {
            for (int m = 0; m < MODELS.length; m++) {
                try {
                    String answer = callModel(MODELS[m], body);
                    if (answer != null) {
                        logReply(prompt, answer);
                        return answer;
                    }
                } catch (AIServiceException error) {
                    lastProblem = error.getMessage();
                    // only auth errors (401/403) kill the service for good
                    if (error.getMessage().indexOf("401") >= 0
                            || error.getMessage().indexOf("403") >= 0) {
                        markUnavailable();
                        throw error;
                    }
                }
            }
            if (round == 0) {
                sleepQuietly(RETRY_PAUSE_MS);
            }
        }
        throw new AIServiceException("The AI service is busy right now ("
                + (lastProblem == null ? "no model answered" : lastProblem)
                + "). Try again in a minute.");
    }

    /** Call one Gemini model; returns the answer text or throws. */
    private String callModel(String model, String body) throws AIServiceException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(BASE_URL + model + ":generateContent?key=" + apiKey);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setDoOutput(true);

            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int status = connection.getResponseCode();
            String response = readStream(status >= 200 && status < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream());

            if (status < 200 || status >= 300) {
                throw new AIServiceException("model " + model
                        + " returned error " + status);
            }
            return extractAnswer(response);
        } catch (IOException error) {
            throw new AIServiceException(
                    "model " + model + " could not be reached", null);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** Small pause between retry rounds; never crashes on interrupt. */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    /** Build the Gemini request JSON with basic String joining (no library). */
    private String buildRequestBody(String prompt) {
        String safePrompt = Json.escape(trimToLimit(prompt));
        return "{\"contents\":[{\"parts\":[{\"text\":\"" + safePrompt + "\"}]}]}";
    }

    /** Keep prompts within a sensible size. */
    private String trimToLimit(String prompt) {
        if (prompt == null) {
            return "";
        }
        return prompt.length() <= MAX_PROMPT_CHARS
                ? prompt
                : prompt.substring(0, MAX_PROMPT_CHARS);
    }

    /** Read the whole response stream as text. */
    private String readStream(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line);
            }
        }
        return text.toString();
    }

    /**
     * Pull the model's answer out of a Gemini response
     * using indexOf/substring only (no JSON library).
     * The reply looks like: ..."candidates":[{"content":{"parts":[{"text":"HERE"}]...
     */
    private String extractAnswer(String response) {
        // The answer sits in the first ..."text":"HERE"...
        int text = response.indexOf("\"text\":\"");
        if (text < 0) {
            return null;
        }
        int start = text + "\"text\":\"".length();
        StringBuilder value = new StringBuilder();
        int i = start;
        while (i < response.length()) {
            char c = response.charAt(i);
            if (c == '\\') {
                if (i + 1 >= response.length()) {
                    break;
                }
                char next = response.charAt(i + 1);
                if (next == 'n') { value.append('\n'); }
                else if (next == 'r') { value.append('\r'); }
                else if (next == 't') { value.append('\t'); }
                else { value.append(next); }
                i += 2;
                continue;
            }
            if (c == '"') {
                break;
            }
            value.append(c);
            i++;
        }
        return value.toString();
    }

    /** Remember a failure so the next call fails fast instead of hanging. */
    private void markUnavailable() {
        this.unavailable = true;
    }

    /** Allow retrying after a failure (e.g. after the user adds a key). */
    public void reset() {
        this.unavailable = false;
    }

    /** Log every AI reply that is shown to a user (assignment rule). */
    private void logReply(String prompt, String answer) {
        String shortPrompt = prompt.replace('\n', ' ');
        if (shortPrompt.length() > 200) {
            shortPrompt = shortPrompt.substring(0, 200);
        }
        String line = FileStore.record(FileStore.timestamp(), shortPrompt, answer);
        FileStore.appendLine(AI_LOG, line);
    }
}
