
package ma.youcode.affiliatlink.common;

public class DuplicateEmailException extends BusinessRuleException {

    public DuplicateEmailException() {
        super("An account already uses this email address");
    }
}
