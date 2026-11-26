package studyquiz.exceptions;

/**
 * UnsupportedFileException.java
 * Thrown by MaterialManager.store when the uploaded file is not a
 * PDF, PPTX or TXT file (decided by the file extension). Callers catch
 * it and show the list of accepted file types.
 */
public class UnsupportedFileException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with a message naming the unsupported file. */
    public UnsupportedFileException(String message) {
        super(message);
    }
}
