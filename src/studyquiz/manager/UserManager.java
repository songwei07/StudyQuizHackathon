package studyquiz.manager;


import studyquiz.exceptions.DuplicateUserException;
import studyquiz.exceptions.InvalidInputException;
import studyquiz.exceptions.LoginFailedException;
import studyquiz.model.User;
import studyquiz.util.FileStore;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * UserManager.java
 * Stores all users in ONE plain Java array with a separate counter
 * (assignment rule: no ArrayList/HashMap for application objects).
 * Users are loaded from data/users.txt at startup and saved after changes.
 *
 * File format (data/users.txt), one user per line:
 *   userId|role|displayName|username|password
 */
public class UserManager {

    /** Maximum users the array can hold. */
    private static final int MAX_USERS = 1000;

    /** The user array and its counter (STRICT assignment rule). */
    private User[] users;
    private int userCount;

    public UserManager() {
        this.users = new User[MAX_USERS];
        this.userCount = 0;
        load();
    }

    /** Load users.txt into the array at startup. */
    private void load() {
        String[] lines = FileStore.readLines("users.txt");
        for (int i = 0; i < lines.length && userCount < MAX_USERS; i++) {
            User user = User.fromLine(lines[i]);
            if (user != null) {
                users[userCount] = user;
                userCount++;
            }
        }
    }

    /** Save the whole array back to users.txt. */
    private void save() {
        String[] lines = new String[userCount];
        for (int i = 0; i < userCount; i++) {
            lines[i] = users[i].toLine();
        }
        FileStore.writeLines("users.txt", lines);
    }

    /** Find a user by id with a loop; returns null when absent. */
    public synchronized User findById(String userId) {
        if (userId == null) {
            return null;
        }
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUserId().equals(userId)) {
                return users[i];
            }
        }
        return null;
    }

    /** Find a member by username (loop search). */
    public synchronized User findByUsername(String username) {
        if (username == null) {
            return null;
        }
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUsername().equalsIgnoreCase(username)) {
                return users[i];
            }
        }
        return null;
    }

    /** Create a new guest user with a unique id. */
    public synchronized User createGuest() {
        String id = "G" + System.currentTimeMillis() % 100000;
        while (findById(id) != null) {
            id = id + "0";
        }
        User guest = new User(id, "GUEST", "Guest", "", "");
        if (userCount < MAX_USERS) {
            users[userCount] = guest;
            userCount++;
            save();
        }
        return guest;
    }

    /**
     * Register a new member. Returns the created user.
     * The password is stored as a SHA-256 hash, never as plain text.
     * Throws InvalidInputException for a bad username/password format
     * and DuplicateUserException when the username is already taken
     * (business rules checked in Java; callers catch both).
     * When guestId is given, the guest's earlier attempts are re-attached
     * to the new account (ProgressManager.reassignAttempts).
     */
    public synchronized User register(String displayName, String username, String password, String guestId)
            throws InvalidInputException, DuplicateUserException {
        if (username == null || !username.matches("[A-Za-z0-9]{3,20}")) {
            throw new InvalidInputException("Username must be 3-20 letters or digits.");
        }
        if (password == null || password.length() < 6) {
            throw new InvalidInputException("Password must be at least 6 characters.");
        }
        if (findByUsername(username) != null) {
            throw new DuplicateUserException("That username is already taken.");
        }
        if (userCount >= MAX_USERS) {
            throw new InvalidInputException("Maximum user limit reached on this server.");
        }
        String id = "U" + nextMemberNumber();
        User member = new User(id, "MEMBER",
                displayName == null || displayName.trim().isEmpty() ? username : displayName.trim(),
                username, hashPassword(password));
        users[userCount] = member;
        userCount++;
        save();
        return member;
    }

    /** Member ids increase by one: U1, U2, U3... */
    private int nextMemberNumber() {
        int max = 0;
        for (int i = 0; i < userCount; i++) {
            String id = users[i].getUserId();
            if (id.startsWith("U")) {
                try {
                    int number = Integer.parseInt(id.substring(1));
                    if (number > max) {
                        max = number;
                    }
                } catch (NumberFormatException error) {
                    // ignore malformed ids
                }
            }
        }
        return max + 1;
    }

    /**
     * Check username + password; returns the member or throws
     * LoginFailedException when either is wrong.
     * Passwords are stored as SHA-256 hashes. Old accounts created
     * before hashing still work: if the plain text matches (legacy
     * format), the user is logged in AND the stored password is
     * upgraded to a hash on disk.
     */
    public synchronized User login(String username, String password) throws LoginFailedException {
        User user = findByUsername(username);
        if (user == null || password == null) {
            throw new LoginFailedException("Wrong username or password.");
        }
        String stored = user.getPassword();
        if (isHashed(stored)) {
            // Normal path: constant-time hash comparison.
            byte[] expected = stored.getBytes(StandardCharsets.UTF_8);
            byte[] actual = hashPassword(password).getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new LoginFailedException("Wrong username or password.");
            }
        } else {
            // Legacy plain-text account: accept once, then upgrade to a hash.
            if (!MessageDigest.isEqual(
                    stored.getBytes(StandardCharsets.UTF_8),
                    password.getBytes(StandardCharsets.UTF_8))) {
                throw new LoginFailedException("Wrong username or password.");
            }
            user = upgradeLegacyPassword(user, password);
        }
        return user;
    }

    /** True when the stored value is already a SHA-256 hex hash (64 hex chars). */
    private boolean isHashed(String stored) {
        return stored != null && stored.length() == 64
                && stored.matches("[0-9a-f]+");
    }

    /**
     * Replace a legacy plain-text password with its hash in memory and
     * in users.txt. Returns a new User object (fields are final).
     */
    private User upgradeLegacyPassword(User original, String plainPassword) {
        User upgraded = new User(original.getUserId(), original.getRole(),
                original.getDisplayName(), original.getUsername(),
                hashPassword(plainPassword));
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUserId().equals(original.getUserId())) {
                users[i] = upgraded;
                break;
            }
        }
        save();
        return upgraded;
    }

    /**
     * Hash a password with SHA-256 (java.security.MessageDigest, no
     * libraries) and return it as 64 lowercase hex characters.
     */
    private String hashPassword(String plain) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(plain.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (int i = 0; i < hash.length; i++) {
                hex.append(Character.forDigit((hash[i] >> 4) & 0xF, 16));
                hex.append(Character.forDigit(hash[i] & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException error) {
            // SHA-256 is required by the Java spec, so this never happens;
            // fall back to plain text rather than crash registration.
            return plain == null ? "" : plain;
        }
    }

    /** Total registered members (for reports). */
    public synchronized int memberCount() {
        int count = 0;
        for (int i = 0; i < userCount; i++) {
            if (users[i].isMember()) {
                count++;
            }
        }
        return count;
    }

    /** All members as a fresh exact-size array (for the leaderboard). */
    public synchronized User[] allMembers() {
        User[] members = new User[memberCount()];
        int index = 0;
        for (int i = 0; i < userCount; i++) {
            if (users[i].isMember()) {
                members[index] = users[i];
                index++;
            }
        }
        return members;
    }
}
