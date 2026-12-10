package tableturn;

/** Raised when API or model input violates a validation contract. */
public class ValidationException extends ApiException {
    /**
     * Creates a validation error suitable for an HTTP JSON response.
     *
     * @param message explanation of the invalid input
     */
    public ValidationException(String message) {
        super(400, message);
    }
}
