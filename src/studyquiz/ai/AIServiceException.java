package studyquiz.ai;

/**
 * AIServiceException.java
 * Thrown when the AI service cannot be used - for example the API key in
 * config.txt is missing or invalid, or the internet connection fails.
 * The application catches this exception wherever AI is used, shows a
 * clear fallback message and keeps working normally. It must NEVER crash.
 */
public class AIServiceException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with a human-readable explanation of what went wrong. */
    public AIServiceException(String message) {
        super(message);
    }

    /** Create with an explanation and the underlying technical cause. */
    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
