package ma.youcode.affiliatlink.auth.dto;

public record IssuedRefreshToken(String token, Long sessionId) {
    @Override
    public String toString() {
        return "IssuedRefreshToken[REDACTED]";
    }
}
