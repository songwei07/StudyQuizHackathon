package studyquiz.exceptions;

/**
 * InvalidInputException.java
 * Thrown when the user (or the frontend) sends input that breaks a
 * business rule - for example an unknown difficulty, a quiz length
 * outside 5-20, an empty file or an already-answered question.
 * Every caller catches it and shows the message to the user, so invalid
 * input never crashes the app (assignment rule R6).
 */
public class InvalidInputException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with a human-readable explanation of the invalid input. */
    public InvalidInputException(String message) {
        super(message);
    }
}
