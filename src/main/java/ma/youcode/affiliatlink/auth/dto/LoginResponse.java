package ma.youcode.affiliatlink.auth.dto;

public record LoginResponse(String accessToken, String refreshToken) {
    @Override
    public String toString() {
        return "LoginResponse[REDACTED]";
    }
}
