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
import studyquiz.manager.MistakeManager;
import studyquiz.manager.ProgressManager;
import studyquiz.manager.QuestionBank;
import studyquiz.manager.QuizManager;
import studyquiz.manager.RevisionPlannerManager;
import studyquiz.manager.TutorManager;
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

    /** Maximum HTTP request body accepted by the server (6 MB: 5 MB upload + headroom). */
    private static final int MAX_REQUEST_BYTES = 6 * 1024 * 1024;

    /** Canonical root directory for static frontend files. */
    private static final Path FRONTEND_ROOT = Paths.get("frontend").toAbsolutePath().normalize();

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
        this(users, bank, progress, materials, quizzes, flags,
                new MistakeManager(), new RevisionPlannerManager(), null);
    }

    public QuizServer(UserManager users, QuestionBank bank, ProgressManager progress,
                      MaterialManager materials, QuizManager quizzes, FlagManager flags,
                      MistakeManager mistakes, RevisionPlannerManager planner, TutorManager tutor) {
        this.router = new ApiRouter(users, bank, progress, materials, quizzes,
                flags, mistakes, planner, tutor);
    }

    /** Resolve the listening port: PORT env var (for cloud hosts like Render) or default 8765. */
    public static int resolvePort() {
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            try {
                int parsed = Integer.parseInt(envPort.trim());
                if (parsed > 0 && parsed <= 65535) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
                // Fall back to default local port.
            }
        }
        return PORT;
    }

    /** Start the server on the resolved port. */
    public void start() throws IOException {
        int port = resolvePort();
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new StaticHandler());
        server.createContext("/api/", new ApiHandler());
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("StudyMate server running at http://localhost:" + port);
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
            // Handle CORS preflight requests so a separate static frontend (e.g. Vercel) can call this API.
            if ("OPTIONS".equalsIgnoreCase(method)) {
                applyCorsHeaders(exchange);
                applySecurityHeaders(exchange);
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            String path = exchange.getRequestURI().getPath();
            // The body is read ONCE here with a hard size cap to prevent OOM DoS;
            // uploads need the raw bytes, JSON endpoints need the UTF-8 text form.
            byte[] rawBody;
            try (InputStream in = exchange.getRequestBody()) {
                rawBody = readBounded(in, MAX_REQUEST_BYTES);
            }
            if (rawBody == null) {
                sendJson(exchange, 413, "{\"error\":\"Request body is too large (max 6 MB).\"}");
                return;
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

    /** Read up to maxBytes from a stream; returns null if the stream exceeds the cap. */
    private byte[] readBounded(InputStream in, int maxBytes) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(chunk)) >= 0) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            buffer.write(chunk, 0, read);
        }
        return buffer.toByteArray();
    }

    /** Add CORS headers so the frontend works both same-origin and from Vercel. */
    private void applyCorsHeaders(HttpExchange exchange) {
        Headers responseHeaders = exchange.getResponseHeaders();
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        responseHeaders.set("Access-Control-Allow-Origin",
                (origin != null && !origin.trim().isEmpty()) ? origin : "*");
        responseHeaders.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        responseHeaders.set("Access-Control-Allow-Headers", "Content-Type, X-User-Id, X-File-Name");
        responseHeaders.set("Vary", "Origin");
    }

    /** Add baseline security headers to every HTTP response. */
    private void applySecurityHeaders(HttpExchange exchange) {
        Headers responseHeaders = exchange.getResponseHeaders();
        responseHeaders.set("X-Content-Type-Options", "nosniff");
        responseHeaders.set("X-Frame-Options", "DENY");
        responseHeaders.set("Referrer-Policy", "strict-origin-when-cross-origin");
    }

    /** Send a JSON reply with the right status. */
    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        applyCorsHeaders(exchange);
        applySecurityHeaders(exchange);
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
            if (path == null || path.equals("/")) {
                path = "/index.html";
            }
            // Strip all leading slashes so paths like "//etc/passwd" cannot resolve
            // outside the frontend root, and reject traversal attempts.
            String relative = path;
            while (relative.startsWith("/")) {
                relative = relative.substring(1);
            }
            if (relative.isEmpty()) {
                relative = "index.html";
            }
            if (relative.contains("..") || relative.indexOf('\\') >= 0 || relative.indexOf('\0') >= 0) {
                sendFile(exchange, 400, "text/plain; charset=utf-8",
                        "Bad request.".getBytes(StandardCharsets.UTF_8));
                return;
            }
            Path filePath = FRONTEND_ROOT.resolve(relative).normalize();
            if (!filePath.startsWith(FRONTEND_ROOT)) {
                sendFile(exchange, 400, "text/plain; charset=utf-8",
                        "Bad request.".getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (!Files.exists(filePath) || Files.isDirectory(filePath)) {
                // Unknown page -> serve the app's own 404 text.
                sendFile(exchange, 404, "text/plain; charset=utf-8",
                        "Page not found.".getBytes(StandardCharsets.UTF_8));
                return;
            }
            byte[] bytes = Files.readAllBytes(filePath);
            sendFile(exchange, 200, typeOf(relative), bytes);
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
        applySecurityHeaders(exchange);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
