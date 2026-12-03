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
     * Primary AI: the ILMU API (OpenAI-compatible chat completions).
     * The assignment recommends ILMUcode, which comes with sponsored
     * credits; ilmu-mini-v3.3 is the fast, cost-efficient model.
     */
    private static final String ILMU_URL = "https://api.ilmu.ai/v1/chat/completions";
    private static final String[] ILMU_MODELS = { "ilmu-mini-v3.3", "ilmu-v3.1" };

    /**
     * Secondary AI: Google Gemini (free tier) as a fallback, key passed
     * as a URL parameter. Tried when the ILMU API cannot be reached.
     */
    private static final String GEMINI_BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String[] GEMINI_MODELS = {
            "gemini-3.8-flash",
            "gemini-3.1-flash-lite",
            "gemini-flash-latest"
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
     * Tries the ILMU API models first, then the Gemini free tier as a
     * fallback: when one provider is overloaded or unreachable, the next
     * is tried, with one retry round after a short pause.
     * Throws AIServiceException when everything failed. Callers catch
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

        String lastProblem = null;

        // Round 1: every model once. Round 2: retry after a short pause.
        for (int round = 0; round < 2; round++) {
            for (int m = 0; m < ILMU_MODELS.length; m++) {
                try {
                    String answer = callIlmu(ILMU_MODELS[m], prompt);
                    if (answer != null && !answer.isEmpty()) {
                        logReply(prompt, answer);
                        return answer;
                    }
                } catch (AIServiceException error) {
                    lastProblem = "ILMU " + error.getMessage();
                    if (isAuthError(error.getMessage())) {
                        markUnavailable();
                        throw error;
                    }
                }
            }
            for (int m = 0; m < GEMINI_MODELS.length; m++) {
                try {
                    String answer = callGemini(GEMINI_MODELS[m], prompt);
                    if (answer != null && !answer.isEmpty()) {
                        logReply(prompt, answer);
                        return answer;
                    }
                } catch (AIServiceException error) {
                    lastProblem = "Gemini " + error.getMessage();
                    if (isAuthError(error.getMessage())) {
                        // A broken Gemini key is not fatal: ILMU remains.
                        break;
                    }
                }
            }
            if (round == 0) {
                sleepQuietly(RETRY_PAUSE_MS);
            }
        }
        throw new AIServiceException("The AI service is busy right now ("
                + (lastProblem == null ? "no provider answered" : lastProblem)
                + "). Try again in a minute.");
    }

    /** True when an error text points at an invalid key (401/403). */
    private boolean isAuthError(String message) {
        return message != null && (message.indexOf("401") >= 0
                || message.indexOf("403") >= 0);
    }

    /**
     * Call the ILMU API (OpenAI-compatible chat completions) with one
     * model. Returns the reply text, or throws with the status.
     */
    private String callIlmu(String model, String prompt) throws AIServiceException {
        String body = "{\"model\":\"" + model + "\",\"messages\":[{\"role\":\"user\","
                + "\"content\":\"" + Json.escape(trimToLimit(prompt)) + "\"}]}";
        String response = postJson(ILMU_URL, body, "Authorization", "Bearer " + apiKey);
        return extractChatContent(response);
    }

    /**
     * Call one Gemini model (free tier, key as URL parameter).
     * Returns the reply text, or throws with the status.
     */
    private String callGemini(String model, String prompt) throws AIServiceException {
        String body = "{\"contents\":[{\"parts\":[{\"text\":\""
                + Json.escape(trimToLimit(prompt)) + "\"}]}]}";
        String response = postJson(GEMINI_BASE_URL + model + ":generateContent?key="
                + apiKey, body, null, null);
        return extractText(response);
    }

    /**
     * Shared HTTP POST for both providers: sends JSON, reads the reply,
     * throws AIServiceException with the status on non-2xx answers.
     */
    private String postJson(String urlText, String body, String headerName,
                            String headerValue) throws AIServiceException {
        HttpURLConnection connection = null;
        try {
            URL url = java.net.URI.create(urlText).toURL();
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            if (headerName != null && headerValue != null) {
                connection.setRequestProperty(headerName, headerValue);
            }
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
                throw new AIServiceException("returned error " + status);
            }
            return response;
        } catch (IOException error) {
            throw new AIServiceException("could not be reached ("
                    + error.getClass().getSimpleName() + ")", null);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Pull the assistant message out of an OpenAI-style chat reply
     * ({"choices":[{"message":{"content":"HERE"}}]}) with indexOf/substring.
     */
    private String extractChatContent(String response) {
        int content = response.indexOf("\"content\":\"");
        if (content < 0) {
            return null;
        }
        return unescapeJsonString(response, content + "\"content\":\"".length());
    }

    /**
     * Pull the answer out of a Gemini reply
     * (..."candidates":[{"content":{"parts":[{"text":"HERE"}]...) the
     * same way.
     */
    private String extractText(String response) {
        int text = response.indexOf("\"text\":\"");
        if (text < 0) {
            return null;
        }
        return unescapeJsonString(response, text + "\"text\":\"".length());
    }

    /** Read one JSON string starting after its opening quote, handling escapes. */
    private String unescapeJsonString(String json, int start) {
        StringBuilder value = new StringBuilder();
        int i = start;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '\\') {
                if (i + 1 >= json.length()) {
                    break;
                }
                char next = json.charAt(i + 1);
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
        return value.toString().trim();
    }

    /** Small pause between retry rounds; never crashes on interrupt. */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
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
