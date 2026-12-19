package ma.youcode.affiliatlink.affiliate.security;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class PostbackRateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final ConcurrentHashMap<Long, Counter> counters =
            new ConcurrentHashMap<>();

    private final AtomicLong nextCleanup = new AtomicLong();
    private final Clock clock;
    private final int maximum;

    public PostbackRateLimiter(
            Clock clock,
            AffiliateProperties affiliateProperties) {

        this.clock = clock;
        this.maximum = affiliateProperties.postback().maxPerMinute();
    }

    public void check(Long advertiserId) {
        if (advertiserId == null) {
            throw new IllegalArgumentException("Advertiser id is required");
        }

        Instant now = clock.instant();
        long cleanupAt = nextCleanup.get();

        if (now.toEpochMilli() >= cleanupAt
                && nextCleanup.compareAndSet(
                cleanupAt, now.plus(WINDOW).toEpochMilli())) {

            counters.entrySet().removeIf(
                    entry -> !now.isBefore(entry.getValue().resetAt()));
        }

        AtomicLong retryAfter = new AtomicLong();

        counters.compute(
                advertiserId,
                (id, counter) -> {
                    if (counter == null || !now.isBefore(counter.resetAt())) {
                        return new Counter(now.plus(WINDOW), 1);
                    }

                    if (counter.used() >= maximum) {
                        long milliseconds =
                                Duration.between(now, counter.resetAt()).toMillis();

                        retryAfter.set(Math.max(1, (milliseconds + 999) / 1000));

                        return counter;
                    }

                    return new Counter(
                            counter.resetAt(), counter.used() + 1);
                });

        if (retryAfter.get() > 0) {
            throw new PostbackRateLimitException(retryAfter.get());
        }
    }

    private record Counter(Instant resetAt, int used) {}
}