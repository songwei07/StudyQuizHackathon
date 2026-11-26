package studyquiz.exceptions;

/**
 * QuestionNotFoundException.java
 * Thrown when an answer is checked against a quiz session or a question
 * that does not exist - for example a session that expired (it was
 * removed after finishing) or a question id that is not part of the
 * current quiz. Callers catch it and tell the student to start a new
 * quiz instead of crashing.
 */
public class QuestionNotFoundException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with a message naming what could not be found. */
    public QuestionNotFoundException(String message) {
        super(message);
    }
}
