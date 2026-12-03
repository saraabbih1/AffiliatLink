package ma.youcode.affiliatlink.auth.exception;

public class InvalidLoginException extends RuntimeException {

    public InvalidLoginException() {
        super("Invalid login credentials");
    }
}