package studyquiz.exceptions;

/**
 * DataFileException.java
 * Thrown by FileStore when a data file in the data/ folder cannot be
 * read or written (missing permissions, disk error, ...). The managers
 * catch it when loading (and start with whatever data was readable) and
 * when saving (and keep working in memory), so a file problem never
 * crashes the app.
 */
public class DataFileException extends Exception {

    /** Serial id (Exception is serializable, so we provide a stable one). */
    private static final long serialVersionUID = 1L;

    /** Create with a message naming the file and the problem. */
    public DataFileException(String message) {
        super(message);
    }

    /** Create with a message and the underlying technical cause. */
    public DataFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
