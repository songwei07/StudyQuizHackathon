package studyquiz.model;

import studyquiz.util.FileStore;

/**
 * User.java
 * One user of StudyQuiz. Two roles exist, decided by the backend:
 *   GUEST  - anonymous visitor, progress kept in the browser session
 *   MEMBER - registered user, earns points and appears on the leaderboard
 * Guests are upgraded to members when they sign up; their earlier
 * attempts are attached to the new account.
 */
public class User {

    /** Unique id, e.g. "G123" for guests or "U1" for members. */
    private final String userId;

    /** "GUEST" or "MEMBER". */
    private final String role;

    /** Name shown on the site and the leaderboard. */
    private final String displayName;

    /** Login username (empty for guests). */
    private final String username;

    /** Login password (empty for guests; plain text is fine for a demo). */
    private final String password;

    public User(String userId, String role, String displayName,
                String username, String password) {
        this.userId = userId;
        this.role = role;
        this.displayName = displayName;
        this.username = username;
        this.password = password;
    }

    public String getUserId() { return userId; }
    public String getRole() { return role; }
    public String getDisplayName() { return displayName; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }

    /** True when this user is a registered member. */
    public boolean isMember() {
        return "MEMBER".equals(role);
    }

    /**
     * One data-file line for users.txt. displayName/username/password go
     * through FileStore.saveValue so a "|" or ";" typed by the user cannot
     * split the record into extra fields.
     */
    public String toLine() {
        return userId + "|" + role + "|" + FileStore.saveValue(displayName)
                + "|" + FileStore.saveValue(username) + "|" + FileStore.saveValue(password);
    }

    /** Rebuild a user from one line of users.txt (unescaping saved values). */
    public static User fromLine(String line) {
        String[] f = line.split("\\|");
        if (f.length < 5) {
            return null;
        }
        return new User(FileStore.loadValue(f[0]), FileStore.loadValue(f[1]),
                FileStore.loadValue(f[2]), FileStore.loadValue(f[3]),
                FileStore.loadValue(f[4]));
    }
}
