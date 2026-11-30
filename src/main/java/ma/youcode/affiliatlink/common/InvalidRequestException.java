package ma.youcode.affiliatlink.common;

/** An invalid value supplied by an API caller, rather than an unexpected programming error. */
public class InvalidRequestException extends IllegalArgumentException {
    private final String field;

    public InvalidRequestException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
