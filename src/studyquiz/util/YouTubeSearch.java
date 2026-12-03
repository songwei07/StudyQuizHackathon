package studyquiz.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * YouTubeSearch.java
 * Finds real YouTube videos for a search phrase. It downloads the
 * YouTube results page and reads the video ids and titles straight out
 * of the HTML with indexOf/substring - the same plain-String approach
 * the assignment requires for JSON, and no external libraries.
 *
 * The result is a plain 2D String array of rows
 * [videoId, title, channel] with no collections involved.
 */
public final class YouTubeSearch {

    /** How many videos to return per search. */
    private static final int MAX_RESULTS = 6;

    private static final String SEARCH_URL =
            "https://www.youtube.com/results?search_query=";

    private YouTubeSearch() {
        // Utility class - no objects needed.
    }

    /** One found video: id, title and channel. */
    public static class Video {
        public final String id;
        public final String title;
        public final String channel;

        public Video(String id, String title, String channel) {
            this.id = id;
            this.title = title;
            this.channel = channel;
        }

        /** https://www.youtube.com/watch?v=ID */
        public String watchUrl() {
            return "https://www.youtube.com/watch?v=" + id;
        }

        /** YouTube's own preview image for this video. */
        public String thumbnailUrl() {
            return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
        }
    }

    /**
     * Search YouTube for a phrase and return up to MAX_RESULTS videos.
     * Returns an empty array when the page cannot be fetched - callers
     * treat that as "no videos found", never as a crash.
     */
    public static Video[] search(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) {
            return new Video[0];
        }
        try {
            String query = java.net.URLEncoder.encode(
                    phrase.trim(), StandardCharsets.UTF_8);
            String html = fetch(SEARCH_URL + query);
            return extractVideos(html);
        } catch (IOException error) {
            System.err.println("YouTube search failed: " + error.getMessage());
            return new Video[0];
        }
    }

    /**
     * Search YouTube and return only the first result (or null when
     * nothing was found). Used to resolve one concept to one video.
     */
    public static Video firstResult(String phrase) {
        Video[] videos = search(phrase);
        return videos.length > 0 ? videos[0] : null;
    }

    /** Download a page as text (HttpURLConnection, like AIHelper). */
    private static String fetch(String urlText) throws IOException {
        HttpURLConnection connection = null;
        try {
            URL url = java.net.URI.create(urlText).toURL();
            connection = (HttpURLConnection) url.openConnection();
            // A normal browser user-agent: YouTube serves full HTML to it.
            connection.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/124.0 Safari/537.36");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            try (InputStream in = connection.getInputStream()) {
                return readAll(in);
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readAll(InputStream stream) throws IOException {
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
     * Pull videos out of the results page. YouTube embeds the initial
     * data as JSON inside a script tag; every video appears as
     * "videoId":"XXXXXXXXXXX" and nearby "title":{"runs":[{"text":"...
     * Both are read with indexOf/substring loops, no parser.
     */
    private static Video[] extractVideos(String html) {
        Video[] found = new Video[MAX_RESULTS];
        int count = 0;
        int cursor = 0;
        while (count < MAX_RESULTS) {
            int idStart = html.indexOf("\"videoId\":\"", cursor);
            if (idStart < 0) {
                break;
            }
            int idValueStart = idStart + "\"videoId\":\"".length();
            int idEnd = html.indexOf('"', idValueStart);
            if (idEnd < 0) {
                break;
            }
            String id = html.substring(idValueStart, idEnd);

            // Skip ids we already stored (duplicates appear in the page).
            boolean duplicate = false;
            for (int i = 0; i < count; i++) {
                if (found[i].id.equals(id)) {
                    duplicate = true;
                    break;
                }
            }
            cursor = idEnd;
            if (duplicate || id.length() != 11) {
                continue;
            }

            // The title follows shortly after the videoId inside the
            // same videoRenderer block: look ahead for the nearest
            // "title":{"runs":[{"text":"..."}]}
            String title = readNearbyTitle(html, idEnd);
            String channel = readNearbyChannel(html, idEnd);
            if (title != null) {
                found[count] = new Video(id, title,
                        channel == null ? "" : channel);
                count++;
            }
        }

        // Exact-size copy (plain array, no collections).
        Video[] result = new Video[count];
        for (int i = 0; i < count; i++) {
            result[i] = found[i];
        }
        return result;
    }

    /** Nearest "title" field after the videoId position. */
    private static String readNearbyTitle(String html, int from) {
        int t = html.indexOf("\"title\":{\"runs\":[{\"text\":\"", from);
        if (t < 0) {
            return null;
        }
        int valueStart = t + "\"title\":{\"runs\":[{\"text\":\"".length();
        int end = html.indexOf('"', valueStart);
        if (end < 0) {
            return null;
        }
        return unescape(html.substring(valueStart, end));
    }

    /** Nearest channel owner name after the videoId position. */
    private static String readNearbyChannel(String html, int from) {
        int c = html.indexOf("\"ownerText\":{\"runs\":[{\"text\":\"", from);
        if (c < 0) {
            return null;
        }
        int valueStart = c + "\"ownerText\":{\"runs\":[{\"text\":\"".length();
        int end = html.indexOf('"', valueStart);
        if (end < 0) {
            return null;
        }
        return unescape(html.substring(valueStart, end));
    }

    /** Decode the common JSON escapes YouTube uses in titles. */
    private static String unescape(String text) {
        return text.replace("\\u0026", "&").replace("\\\"", "\"")
                .replace("\\\\", "\\").replace("\\/", "/");
    }
}
