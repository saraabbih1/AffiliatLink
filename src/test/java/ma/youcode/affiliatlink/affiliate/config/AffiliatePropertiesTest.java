package ma.youcode.affiliatlink.affiliate.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class AffiliatePropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(AffiliateConfiguration.class)
                    .withPropertyValues(
                            "affiliatlink.affiliate.attribution-window=30d",
                            "affiliatlink.affiliate.dedup-window=10m",
                            "affiliatlink.affiliate.postback.max-per-minute=60"
                    );

    @Test
    void bindsConfigurationProperties() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            AffiliateProperties properties =
                    context.getBean(AffiliateProperties.class);

            assertThat(properties.attributionWindow())
                    .isEqualTo(Duration.ofDays(30));

            assertThat(properties.dedupWindow())
                    .isEqualTo(Duration.ofMinutes(10));

            assertThat(properties.postback().maxPerMinute())
                    .isEqualTo(60);
        });
    }

    @Test
    void supportsCustomConfiguration() {
        contextRunner.withPropertyValues(
                "affiliatlink.affiliate.attribution-window=7d",
                "affiliatlink.affiliate.dedup-window=20m",
                "affiliatlink.affiliate.postback.max-per-minute=5"
        ).run(context -> {
            assertThat(context).hasNotFailed();

            AffiliateProperties properties =
                    context.getBean(AffiliateProperties.class);

            assertThat(properties.attributionWindow())
                    .isEqualTo(Duration.ofDays(7));

            assertThat(properties.dedupWindow())
                    .isEqualTo(Duration.ofMinutes(20));

            assertThat(properties.postback().maxPerMinute())
                    .isEqualTo(5);
        });
    }

    @Test
    void rejectsInvalidPostbackLimit() {
        contextRunner.withPropertyValues(
                "affiliatlink.affiliate.postback.max-per-minute=0"
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsNegativeAttributionWindow() {
        contextRunner.withPropertyValues(
                "affiliatlink.affiliate.attribution-window=-1d"
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsZeroDedupWindow() {
        contextRunner.withPropertyValues(
                "affiliatlink.affiliate.dedup-window=0m"
        ).run(context -> assertThat(context).hasFailed());
    }
}
