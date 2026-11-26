package studyquiz.exceptions;

/**
 * LoginFailedException.java
 * Thrown by UserManager.login when the username does not exist or the
 * password does not match. The message is deliberately vague (it does
 * not reveal which of the two was wrong). Callers catch it and show a
 * friendly retry message.
 */
public class LoginFailedException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with the generic login-failure message. */
    public LoginFailedException(String message) {
        super(message);
    }
}
