package studyquiz.exceptions;

/**
 * DuplicateUserException.java
 * Thrown by UserManager.register when the chosen username is already
 * taken by another member. The HTTP layer and the console menu catch it
 * and ask the user to pick a different username.
 */
public class DuplicateUserException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with a message naming the duplicated username. */
    public DuplicateUserException(String message) {
        super(message);
    }
}
