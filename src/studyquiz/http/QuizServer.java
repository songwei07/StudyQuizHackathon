package studyquiz.http;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import studyquiz.ai.AIHelper;
import studyquiz.manager.FlagManager;
import studyquiz.manager.MaterialManager;
import studyquiz.manager.ProgressManager;
import studyquiz.manager.QuestionBank;
import studyquiz.manager.QuizManager;
import studyquiz.manager.UserManager;
import studyquiz.util.Json;

/**
 * QuizServer.java
 * The HTTP server (com.sun.net.httpserver.HttpServer). It does TWO jobs:
 *   1. serve the static frontend files (HTML/CSS/JS/images) from /frontend
 *   2. forward every /api/... request to the ApiRouter
 *
 * This class only moves bytes: all logic lives in the manager classes,
 * and all JSON formatting lives in ApiRouter.
 */
public class QuizServer {

    /** The port the website and API share. */
    public static final int PORT = 8765;

    /** Content types by file extension. */
    private static final String[] EXTENSIONS = {
            ".html", ".css", ".js", ".svg", ".png", ".jpg", ".ico", ".txt", ".woff2"
    };
    private static final String[] TYPES = {
            "text/html; charset=utf-8",
            "text/css; charset=utf-8",
            "application/javascript; charset=utf-8",
            "image/svg+xml",
            "image/png",
            "image/jpeg",
            "image/x-icon",
            "text/plain; charset=utf-8",
            "font/woff2"
    };

    private final ApiRouter router;
    private HttpServer server;

    public QuizServer(UserManager users, QuestionBank bank, ProgressManager progress,
                      MaterialManager materials, QuizManager quizzes, FlagManager flags) {
        this.router = new ApiRouter(users, bank, progress, materials, quizzes, flags);
    }

    /** Start the server on the given port. */
    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", new StaticHandler());
        server.createContext("/api/", new ApiHandler());
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("StudyQuiz server running at http://localhost:" + PORT);
        System.out.println("API key configured: " + (new AIHelper().hasApiKey() ? "yes" : "no"));
    }

    /** Stop the server. */
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    /* ================= API requests ================= */

    /** Handler for /api/... requests. */
    private class ApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            // The body is read ONCE here; uploads need the raw bytes,
            // JSON endpoints need the text form of the same bytes.
            byte[] rawBody;
            try (InputStream in = exchange.getRequestBody()) {
                rawBody = in.readAllBytes();
            }
            String body = new String(rawBody, StandardCharsets.UTF_8);
            Headers headers = exchange.getRequestHeaders();

            try {
                String json = router.handle(exchange, method, path, body, rawBody, headers);
                sendJson(exchange, 200, json);
            } catch (ApiRouter.ApiException error) {
                String json = "{\"error\":\"" + Json.escape(error.getMessage()) + "\""
                        + (error.code != null ? ",\"code\":\"" + error.code + "\"" : "")
                        + "}";
                sendJson(exchange, error.status, json);
            } catch (Exception error) {
                // Any unexpected problem must still answer politely.
                System.err.println("Internal error on " + path + ": " + error);
                sendJson(exchange, 500, "{\"error\":\"Something went wrong on the server.\"}");
            }
        }
    }

    /** Send a JSON reply with the right status. */
    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    /* ================= static frontend files ================= */

    /** Serves files from the frontend/ folder. */
    private class StaticHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }
            // Basic protection: no ".." may leave the frontend folder.
            if (path.contains("..")) {
                sendFile(exchange, 400, "text/plain", "Bad request.".getBytes(StandardCharsets.UTF_8));
                return;
            }
            Path filePath = Paths.get("frontend").resolve(path.substring(1)).normalize();
            if (!Files.exists(filePath) || Files.isDirectory(filePath)) {
                // Unknown page -> serve the app's own 404 text.
                sendFile(exchange, 404, "text/plain; charset=utf-8",
                        ("Page not found: " + path).getBytes(StandardCharsets.UTF_8));
                return;
            }
            byte[] bytes = Files.readAllBytes(filePath);
            sendFile(exchange, 200, typeOf(path), bytes);
        }
    }

    /** Content type for a file path by extension. */
    private String typeOf(String path) {
        String lower = path.toLowerCase();
        for (int i = 0; i < EXTENSIONS.length; i++) {
            if (lower.endsWith(EXTENSIONS[i])) {
                return TYPES[i];
            }
        }
        return "application/octet-stream";
    }

    /** Send raw bytes with a content type. */
    private void sendFile(HttpExchange exchange, int status, String contentType, byte[] bytes)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
