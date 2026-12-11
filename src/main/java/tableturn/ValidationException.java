package tableturn;

/** Raised when API or model input violates a validation contract. */
/** Indicates that a domain input or state transition violates its contract. */
public class ValidationException extends ApiException {
    /**
     * Creates a validation error suitable for an HTTP JSON response.
     *
     * @param message explanation of the invalid input
     */
    /**
     * Creates a validation error with HTTP status 400.
     *
     * @param message reason the input was rejected
     */
    public ValidationException(String message) {
        super(400, message);
    }
}
