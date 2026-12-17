package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.offer.dto.UpdateCampaignStatusRequest;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;

import org.junit.jupiter.api.Test;

class ParticipationIT extends AffiliateHttpSupport {
    @Test
    void createsUniqueLinkForThePublisherInTheRealJwtAndRejectsDuplicates() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");

        // Act
        var participation = join(publisher, campaign);

        // Assert
        assertThat(participation.get("publisherId").asLong()).isEqualTo(publisher.profileId());
        assertThat(participation.get("campaignId").asLong()).isEqualTo(campaign.id());
        assertThat(participation.get("code").asText()).matches("[0-9a-f-]{36}");
        assertThat(participation.get("affiliateLink").asText())
                .endsWith("/r/" + participation.get("code").asText());
        assertThat(request("POST", route(campaign), null, publisher.access()).statusCode())
                .isEqualTo(409);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_participations where campaign_id=?",
                                Integer.class,
                                campaign.id()))
                .isEqualTo(1);
    }

    @Test
    void requiresPublisherJwtAndAnActiveCampaign() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPL", "1000", "20");

        // Act / Assert
        problem(request("POST", route(campaign), null, null), 401);
        problem(request("POST", route(campaign), null, owner.access()), 403);
        campaigns.updateCampaignStatus(
                campaign.id(), new UpdateCampaignStatusRequest(CampaignStatus.PAUSED));
        assertThat(request("POST", route(campaign), null, publisher.access()).statusCode())
                .isEqualTo(409);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_participations where campaign_id=?",
                                Integer.class,
                                campaign.id()))
                .isZero();
    }

    @Test
    void concurrentJoinsCreateOnlyOneParticipation() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");

        // Act
        var statuses =
                parallel(
                        () ->
                                request("POST", route(campaign), null, publisher.access())
                                        .statusCode(),
                        () ->
                                request("POST", route(campaign), null, publisher.access())
                                        .statusCode());

        // Assert
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_participations where campaign_id=?",
                                Integer.class,
                                campaign.id()))
                .isEqualTo(1);
    }

    private String route(TestCampaign campaign) {
        return "/api/v1/campaigns/" + campaign.id() + "/participations";
    }
}
