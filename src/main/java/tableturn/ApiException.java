package tableturn;

/** Error that is converted into a JSON {"error": "..."} response. */
public class ApiException extends RuntimeException {
    public final int code;
    public ApiException(int code, String message) {
        super(message);
        this.code = code;
    }
}
