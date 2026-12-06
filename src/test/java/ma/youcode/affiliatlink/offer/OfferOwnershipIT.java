package ma.youcode.affiliatlink.offer;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.offer.entity.Offer;
import ma.youcode.affiliatlink.offer.repository.OfferRepository;
import ma.youcode.affiliatlink.support.HttpApiSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class OfferOwnershipIT extends HttpApiSupport {
    @Autowired OfferRepository offers;

    @Test
    void ownerMayUpdateButAnotherAdvertiserCannotMutateOfferOrTags() throws Exception {
        account(Role.ADMIN); // Keep account IDs distinct from profile IDs.
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        assertThat(owner.accountId().equals(owner.profileId())).isFalse();
        Offer offer = offers.saveAndFlush(new Offer(owner.profileId(), "Original", "Before", "https://example.test/before", "TECH"));
        String route = "/api/offres/" + offer.getId();
        var updated = request("PUT", route, update("Owner edit", "owner-tag"), owner.access());
        assertThat(updated.statusCode()).isEqualTo(200);
        assertThat(json.readTree(updated.body()).get("advertiserId").asLong()).isEqualTo(owner.profileId());

        Map<String, Object> before = jdbc.queryForMap("select * from offer_offers where id = ?", offer.getId());
        var tagsBefore = jdbc.queryForList("select tag_id from offer_offer_tags where offer_id = ? order by tag_id", Long.class, offer.getId());
        String refusedTag = "refused-" + UUID.randomUUID();
        problem(request("PUT", route, update("Unauthorized edit", refusedTag), other.access()), 403);
        assertThat(jdbc.queryForMap("select * from offer_offers where id = ?", offer.getId())).isEqualTo(before);
        assertThat(jdbc.queryForList("select tag_id from offer_offer_tags where offer_id = ? order by tag_id", Long.class, offer.getId())).isEqualTo(tagsBefore);
        assertThat(jdbc.queryForObject("select count(*) from offer_tags where name = ?", Long.class, refusedTag)).isZero();
        assertThat(json.readTree(request("GET", route, null, owner.access()).body()).get("title").asText()).isEqualTo("Owner edit");
    }

    @Test
    void creationCannotAssignOfferToTheAdvertiserSuppliedByClient() throws Exception {
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var created = request("POST", "/api/offres", Map.of("advertiserId", other.profileId(),
                "title", "Trusted owner", "description", "Test", "landingUrl", "https://example.test/offer",
                "niche", "TECH", "tags", List.of("trusted-owner")), owner.access());
        assertThat(created.statusCode()).isEqualTo(201);
        var body = json.readTree(created.body());
        assertThat(body.get("advertiserId").asLong()).isEqualTo(owner.profileId());
        assertThat(jdbc.queryForObject("select advertiser_id from offer_offers where id = ?", Long.class,
                body.get("id").asLong())).isEqualTo(owner.profileId());
    }

    @Test
    void missingTokenAndInsufficientRolesCannotWrite() throws Exception {
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var admin = account(Role.ADMIN);
        var offer = offers.saveAndFlush(new Offer(owner.profileId(), "Unchanged", "Before", "https://example.test/before", "TECH"));
        String route = "/api/offres/" + offer.getId();
        var before = jdbc.queryForMap("select * from offer_offers where id = ?", offer.getId());
        problem(request("PUT", route, update("No auth", "none"), null), 401);
        problem(request("PUT", route, update("Publisher", "none"), publisher.access()), 403);
        problem(request("PUT", route, update("Admin", "none"), admin.access()), 403);
        assertThat(jdbc.queryForMap("select * from offer_offers where id = ?", offer.getId())).isEqualTo(before);
        var creation = Map.of("advertiserId", owner.profileId(), "title", "Not created",
                "landingUrl", "https://example.test/offer", "niche", "TECH");
        Long count = jdbc.queryForObject("select count(*) from offer_offers", Long.class);
        problem(request("POST", "/api/offres", creation, null), 401);
        problem(request("POST", "/api/offres", creation, publisher.access()), 403);
        problem(request("POST", "/api/offres", creation, admin.access()), 403);
        assertThat(jdbc.queryForObject("select count(*) from offer_offers", Long.class)).isEqualTo(count);
    }

    private Map<String, Object> update(String title, String tag) {
        return Map.of("title", title, "description", "Updated description", "landingUrl", "https://example.test/after",
                "niche", "TECH", "tags", List.of(tag));
    }
}
