package tableturn;

/** An expected API failure with an HTTP status code. */
public class ApiException extends RuntimeException {
    /** HTTP response status. */
    public final int code;
    /**
     * Creates an API error response.
     *
     * @param code HTTP status code
     * @param message safe message returned to the caller
     */
    public ApiException(int code, String message) {
        super(message);
        this.code = code;
    }
}
