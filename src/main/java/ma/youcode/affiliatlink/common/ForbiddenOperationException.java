package ma.youcode.affiliatlink.common;

public class ForbiddenOperationException extends RuntimeException {
    public ForbiddenOperationException() {
        super("You do not have permission to access this resource.");
    }
}
