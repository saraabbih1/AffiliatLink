package ma.youcode.affiliatlink.offer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.offer.entity.Offer;
import ma.youcode.affiliatlink.offer.repository.OfferRepository;
import ma.youcode.affiliatlink.support.HttpApiSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class CampaignCreationOwnershipIT extends HttpApiSupport {
    @Autowired OfferRepository offers;

    @Test
    void advertiserCreatesAndActivatesOwnCampaignWhileAnotherOwnerIsDenied() throws Exception {
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var offer = offers.saveAndFlush(new Offer(owner.profileId(), "Owned offer", "Test", "https://example.test/offer", "TECH"));
        var created = request("POST", "/api/offres/" + offer.getId() + "/campaigns", body(), owner.access());
        assertThat(created.statusCode()).isEqualTo(201);
        var id = json.readTree(created.body()).get("id").asLong();
        assertThat(jdbc.queryForObject("select offer_id from offer_campaigns where id = ?", Long.class, id)).isEqualTo(offer.getId());
        problem(request("PATCH", "/api/campaigns/" + id + "/status", Map.of("status", "ACTIVE"), other.access()), 403);
        assertThat(jdbc.queryForObject("select status from offer_campaigns where id = ?", String.class, id)).isEqualTo("DRAFT");
        // Explicitly authorized US8 evolution: only the active owning advertiser may change status.
        assertThat(request("PATCH", "/api/campaigns/" + id + "/status", Map.of("status", "ACTIVE"), owner.access()).statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject("select status from offer_campaigns where id = ?", String.class, id)).isEqualTo("ACTIVE");
        assertThat(request("PATCH", "/api/campaigns/" + id + "/status", Map.of("status", "ACTIVE"), owner.access()).statusCode()).isEqualTo(409);
    }

    @Test
    void anotherAdvertiserCannotCreateCampaignByChangingOfferId() throws Exception {
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var offer = offers.saveAndFlush(new Offer(owner.profileId(), "Another brand", "Test", "https://example.test/brand", "TECH"));
        Long count = jdbc.queryForObject("select count(*) from offer_campaigns", Long.class);
        var before = jdbc.queryForMap("select * from offer_offers where id = ?", offer.getId());
        problem(request("POST", "/api/offres/" + offer.getId() + "/campaigns", body(), other.access()), 403);
        assertThat(jdbc.queryForObject("select count(*) from offer_campaigns", Long.class)).isEqualTo(count);
        assertThat(jdbc.queryForObject("select count(*) from offer_campaigns where offer_id = ?", Long.class, offer.getId())).isZero();
        assertThat(jdbc.queryForMap("select * from offer_offers where id = ?", offer.getId())).isEqualTo(before);
    }

    @Test
    void noTokenPublisherAndAdminCannotCreateCampaign() throws Exception {
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var admin = account(Role.ADMIN);
        var offer = offers.saveAndFlush(new Offer(owner.profileId(), "Offer", "Test", "https://example.test/offer", "TECH"));
        String route = "/api/offres/" + offer.getId() + "/campaigns";
        Long count = jdbc.queryForObject("select count(*) from offer_campaigns", Long.class);
        problem(request("POST", route, body(), null), 401);
        problem(request("POST", route, body(), publisher.access()), 403);
        problem(request("POST", route, body(), admin.access()), 403);
        assertThat(jdbc.queryForObject("select count(*) from offer_campaigns", Long.class)).isEqualTo(count);
    }

    private Map<String, Object> body() {
        return Map.of("name", "Ownership test", "startDate", LocalDate.now().toString(),
                "endDate", LocalDate.now().plusDays(7).toString(), "budget", new BigDecimal("100.00"),
                "payoutModel", "CPC", "payoutValue", BigDecimal.ONE);
    }
}
