package ma.youcode.affiliatlink.affiliate;

import io.micrometer.core.instrument.MeterRegistry;
import ma.youcode.affiliatlink.auth.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "management.metrics.enable.all=true")
class ActuatorMetricsIT extends AffiliateHttpSupport {
    @Autowired MeterRegistry registry;
    @Autowired ma.youcode.affiliatlink.offer.service.CampaignService campaigns;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

    @Test void automaticPauseReplayAndTransactionRollbackDoNotDoubleCount() throws Exception {
        var advertiser = account(Role.ADVERTISER);
        var campaign = campaign(advertiser, "CPA_FIXED", "1000", "50");
        double before = counter("affiliate.campagnes.pauses", "cause", "budget_epuise");
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            campaigns.pauseForExhaustedBudget(campaign.id());
            throw new IllegalStateException("Simulated rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(counter("affiliate.campagnes.pauses", "cause", "budget_epuise")).isEqualTo(before);
        campaigns.pauseForExhaustedBudget(campaign.id());
        campaigns.pauseForExhaustedBudget(campaign.id());
        assertThat(counter("affiliate.campagnes.pauses", "cause", "budget_epuise") - before).isEqualTo(1);
    }

    @Test void concurrentReplayCountsOneCommissionAndEveryPostback() throws Exception {
        var advertiser = account(Role.ADVERTISER);
        var campaign = campaign(advertiser, "CPA_FIXED", "1000", "50");
        var code = join(account(Role.PUBLISHER), campaign).get("code").asText();
        double beforeClicks = counter("affiliate.clics", "facturable", "true");
        var click = click(code);
        assertThat(counter("affiliate.clics", "facturable", "true") - beforeClicks).isEqualTo(1);
        double before = counter("affiliate.commissions", "modele", "CPA");
        long attempts = registry.find("affiliate.postbacks").timers().stream().mapToLong(t -> t.count()).sum();
        assertThat(parallel(
                () -> postback(advertiser, click, "METRIC-REPLAY", "SALE", null).statusCode(),
                () -> postback(advertiser, click, "METRIC-REPLAY", "SALE", null).statusCode()))
                .containsExactlyInAnyOrder(201, 200);
        assertThat(counter("affiliate.commissions", "modele", "CPA") - before).isEqualTo(1);
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(registry.find("affiliate.postbacks").timers().stream().mapToLong(t -> t.count()).sum() - attempts).isEqualTo(2));
        assertThat(postback(advertiser, java.util.UUID.randomUUID(), "UNKNOWN-METRIC", "SALE", null).statusCode()).isEqualTo(404);
        assertThat(counter("affiliate.commissions", "modele", "CPA") - before).isEqualTo(1);
        assertThat(registry.get("affiliate.postbacks").tags("resultat", "refuse", "raison", "CLIC_INCONNU").timer().count()).isPositive();
    }

    private double counter(String name, String key, String value) {
        var counter = registry.find(name).tag(key, value).counter();
        return counter == null ? 0 : counter.count();
    }

    @Test void healthAndProbesArePublicButDetailsAndAdminEndpointsAreProtected() throws Exception {
        for (String path : new String[]{"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            var response = request("GET", path, null, null);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).doesNotContain("jdbc:", "password", "components");
        }
        for (String path : new String[]{"/actuator", "/actuator/info", "/actuator/metrics", "/actuator/env", "/actuator/health/db"})
            assertThat(request("GET", path, null, null).statusCode()).isEqualTo(401);
        var advertiser = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        assertThat(request("GET", "/actuator/info", null, advertiser.access()).statusCode()).isEqualTo(403);
        assertThat(request("GET", "/actuator/metrics", null, publisher.access()).statusCode()).isEqualTo(403);
        var admin = account(Role.ADMIN);
        var info = request("GET", "/actuator/info", null, admin.access());
        assertThat(info.statusCode()).isEqualTo(200);
        assertThat(info.body()).contains("version", "name", "description", "contact", "developer", "0.0.1-SNAPSHOT");
        assertThat(request("GET", "/actuator/metrics", null, admin.access()).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/actuator/env", null, admin.access()).statusCode()).isEqualTo(404);
    }
}
