package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Import(RateLimitingIT.TimeConfiguration.class)
@TestPropertySource(properties = "affiliatlink.affiliate.postback.max-per-minute=5")
class RateLimitingIT extends AffiliateHttpSupport {
    @Autowired TestFixtures.MutableClock clock;

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfiguration {
        @Bean
        @Primary
        TestFixtures.MutableClock rateClock() {
            return new TestFixtures.MutableClock();
        }
    }

    @Test
    void sixthRequestIs429BeforeBodyProcessingAndOtherBrandStillWorks() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        body(postback(owner, click, "CMD-1001", "SALE", null), 201);
        clock.advance(Duration.ofMinutes(1));
        // Act
        for (int i = 0; i < 5; i++) body(postback(owner, click, "CMD-1001", "SALE", null), 200);
        var refused = request("POST", "/api/v1/postbacks", Map.of(), owner.access());
        // Assert
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.headers().firstValue("Retry-After").orElseThrow()).isEqualTo("60");
        assertThat(refused.headers().firstValue("Content-Type").orElseThrow())
                .contains("application/problem+json");
        assertThat(json.readTree(refused.body()).get("status").asInt()).isEqualTo(429);
        assertThat(postback(other, UUID.randomUUID(), "OTHER", "SALE", null).statusCode())
                .isEqualTo(404);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_conversions where advertiser_id=?",
                                Integer.class,
                                owner.profileId()))
                .isEqualTo(1);
        assertThat(budgetCommitted(campaign.id())).isEqualByComparingTo("50");
        clock.advance(Duration.ofMinutes(1));
        body(postback(owner, click, "CMD-1001", "SALE", null), 200);
    }

    @Test
    void simultaneousRequestsCannotConsumeMoreThanFivePermits() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        body(postback(owner, click, "RACE", "SALE", null), 201);
        clock.advance(Duration.ofMinutes(1));
        // Act
        var statuses = new java.util.ArrayList<Integer>();
        for (int i = 0; i < 3; i++)
            statuses.addAll(
                    parallel(
                            () -> postback(owner, click, "RACE", "SALE", null).statusCode(),
                            () -> postback(owner, click, "RACE", "SALE", null).statusCode()));
        // Assert
        assertThat(statuses.stream().filter(code -> code == 200).count()).isEqualTo(5);
        assertThat(statuses.stream().filter(code -> code == 429).count()).isEqualTo(1);
        assertThat(budgetCommitted(campaign.id())).isEqualByComparingTo("50");
    }
}
