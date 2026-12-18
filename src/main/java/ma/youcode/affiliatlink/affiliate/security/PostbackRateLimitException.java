package ma.youcode.affiliatlink.affiliate.security;

public class PostbackRateLimitException extends RuntimeException {
    private final long retryAfterSeconds;

    public PostbackRateLimitException(long retryAfterSeconds) {
        super("Postback limit reached for this advertiser; retry after the current minute window");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
