package tableturn;

/** Raised when restaurant data cannot be saved or loaded. */
/** Indicates that application data could not be read or written. */
public class PersistenceException extends RuntimeException {
    /**
     * Creates a persistence exception with an underlying cause.
     *
     * @param message explanation of the persistence failure
     * @param cause underlying I/O or parsing failure
     */
    /**
     * Creates a persistence failure with the underlying cause.
     *
     * @param message description of the failed operation
     * @param cause original I/O or parsing failure
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
