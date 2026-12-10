package tableturn;

/** Raised when restaurant data cannot be saved or loaded. */
public class PersistenceException extends RuntimeException {
    /**
     * Creates a persistence exception with an underlying cause.
     *
     * @param message explanation of the persistence failure
     * @param cause underlying I/O or parsing failure
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
