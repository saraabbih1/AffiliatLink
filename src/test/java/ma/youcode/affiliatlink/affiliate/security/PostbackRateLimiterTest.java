package ma.youcode.affiliatlink.affiliate.security;

import static org.assertj.core.api.Assertions.*;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.TestFixtures.MutableClock;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;

class PostbackRateLimiterTest {

    private AffiliateProperties properties(int maximum) {
        return new AffiliateProperties(
                Duration.ofDays(30),
                Duration.ofMinutes(10),
                new AffiliateProperties.Postback(maximum)
        );
    }

    @Test
    void appliesLimitToEachAdvertiserSeparately() {
        var clock = new MutableClock();
        var limiter = new PostbackRateLimiter(clock, properties(5));

        for (int i = 0; i < 5; i++) limiter.check(15L);

        assertThatThrownBy(() -> limiter.check(15L))
                .isInstanceOfSatisfying(
                        PostbackRateLimitException.class,
                        e -> assertThat(e.getRetryAfterSeconds())
                                .isEqualTo(60));

        assertThatCode(() -> limiter.check(16L))
                .doesNotThrowAnyException();
    }

    @Test
    void roundsRetryAfterUpAndResetsAtExactlyOneMinute() {
        var clock = new MutableClock();
        var limiter = new PostbackRateLimiter(clock, properties(1));

        limiter.check(15L);
        clock.advance(Duration.ofMillis(59001));

        assertThatThrownBy(() -> limiter.check(15L))
                .isInstanceOfSatisfying(
                        PostbackRateLimitException.class,
                        e -> assertThat(e.getRetryAfterSeconds())
                                .isEqualTo(1));

        clock.advance(Duration.ofMillis(999));

        assertThatCode(() -> limiter.check(15L))
                .doesNotThrowAnyException();
    }

    @Test
    void neverGrantsMorePermitsUnderConcurrentRequests() throws Exception {
        var limiter = new PostbackRateLimiter(
                new MutableClock(), properties(5));

        ExecutorService executor = Executors.newFixedThreadPool(12);

        try {
            List<Callable<Boolean>> calls =
                    java.util.stream.IntStream.range(0, 100)
                            .mapToObj(i -> (Callable<Boolean>) () -> {
                                try {
                                    limiter.check(15L);
                                    return true;
                                } catch (PostbackRateLimitException e) {
                                    return false;
                                }
                            })
                            .toList();

            int accepted = 0;

            for (Future<Boolean> f : executor.invokeAll(calls)) {
                if (f.get()) accepted++;
            }

            assertThat(accepted).isEqualTo(5);

        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AffiliateProperties.Postback(0));
    }
}