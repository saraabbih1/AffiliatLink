package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Map;

class EventSynchronizationIT extends AffiliateHttpSupport {
    @Autowired CampaignApi campaignApi;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void budgetEventPausesCampaignDisablesLinksAndPreservesHistoricalCommission() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPC", "400", "400");
        String code = join(publisher, campaign).get("code").asText();
        // Act
        click(code);
        // Assert
        stopped(campaign.id(), "PAUSED");
        assertThat(request("GET", "/r/" + code, null, null).statusCode()).isEqualTo(404);
        assertThat(budgetCommitted(campaign.id())).isEqualByComparingTo("400");
        assertThat(
                        body(
                                        request(
                                                "GET",
                                                "/api/v1/publishers/me/commissions",
                                                null,
                                                publisher.access()),
                                        200)
                                .get("totalElements")
                                .asLong())
                .isEqualTo(1);
    }

    @Test
    void advertiserSuspensionPropagatesAcrossModulesAndKeepsHistory() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var administrator = account(Role.ADMIN);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        String code = join(publisher, campaign).get("code").asText();
        long commission = saleCommission(owner, click(code), "PAST");
        body(
                request(
                        "PATCH",
                        "/api/v1/commissions/" + commission + "/validate",
                        null,
                        owner.access()),
                200);
        // Act
        assertThat(
                        request(
                                        "PATCH",
                                        "/api/admin/profiles/" + owner.profileId() + "/status",
                                        Map.of("status", "SUSPENDED"),
                                        administrator.access())
                                .statusCode())
                .isEqualTo(204);
        // Assert
        stopped(campaign.id(), "PAUSED");
        assertThat(request("GET", "/r/" + code, null, null).statusCode()).isEqualTo(404);
        var history =
                body(
                        request(
                                "GET",
                                "/api/v1/publishers/me/commissions",
                                null,
                                publisher.access()),
                        200);
        assertThat(history.get("content").get(0).get("status").asText()).isEqualTo("VALIDEE");
        assertThat(budgetCommitted(campaign.id())).isEqualByComparingTo("50");
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () ->
                                org.mockito.Mockito.verify(
                                                outboundMail, org.mockito.Mockito.atLeastOnce())
                                        .send(
                                                org.mockito.Mockito.argThat(
                                                        (org.springframework.mail.SimpleMailMessage
                                                                        message) ->
                                                                message.getText() != null
                                                                        && message.getText()
                                                                                .contains(
                                                                                        String
                                                                                                .valueOf(
                                                                                                        campaign
                                                                                                                .id())))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PAUSED", "ENDED"})
    void ownerStoppingCampaignDisablesItsParticipations(String state) throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        String code = join(account(Role.PUBLISHER), campaign).get("code").asText();
        // Act
        changeCampaignStatus(owner, campaign.id(), CampaignStatus.valueOf(state));
        // Assert
        stopped(campaign.id(), state);
        assertThat(request("GET", "/r/" + code, null, null).statusCode()).isEqualTo(404);
    }

    @Test
    void activatingAnotherCampaignStopsThePreviouslyActiveCampaignLinks() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var first = campaign(owner, "CPA_FIXED", "1000", "50");
        String code = join(account(Role.PUBLISHER), first).get("code").asText();
        // Act
        campaignForOffer(owner, first.offerId(), "CPA_FIXED", "1000", "50");
        // Assert
        stopped(first.id(), "PAUSED");
        assertThat(request("GET", "/r/" + code, null, null).statusCode()).isEqualTo(404);
    }

    @Test
    void campaignLockRefreshesAnEarlierManagedSnapshotAfterConcurrentPause() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        // Act / Assert: the HTTP request commits in a separate transaction while this one holds an
        // old snapshot.
        assertThatThrownBy(
                        () ->
                                new TransactionTemplate(transactions)
                                        .execute(
                                                status -> {
                                                    campaignApi.getConversionPolicy(campaign.id());
                                                    try {
                                                        changeCampaignStatus(
                                                                owner,
                                                                campaign.id(),
                                                                CampaignStatus.PAUSED);
                                                    } catch (Exception exception) {
                                                        throw new IllegalStateException(exception);
                                                    }
                                                    return campaignApi
                                                            .getActivePayoutTermsForUpdate(
                                                                    campaign.id());
                                                }))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void statusEndpointChecksJwtRoleOwnershipExistenceAndTransitions() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var admin = account(Role.ADMIN);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        String path = "/api/campaigns/" + campaign.id() + "/status";
        var pause = Map.of("status", "PAUSED");
        // Act / Assert
        problem(request("PATCH", path, pause, null), 401);
        problem(request("PATCH", path, pause, "invalid"), 401);
        problem(request("PATCH", path, pause, publisher.access()), 403);
        problem(request("PATCH", path, pause, admin.access()), 403);
        problem(request("PATCH", path, pause, other.access()), 403);
        assertThat(
                        request(
                                        "PATCH",
                                        "/api/campaigns/" + Long.MAX_VALUE + "/status",
                                        pause,
                                        owner.access())
                                .statusCode())
                .isEqualTo(404);
        assertThat(request("PATCH", path, Map.of("status", "ACTIVE"), owner.access()).statusCode())
                .isEqualTo(409);
        assertThat(
                        jdbc.queryForObject(
                                "select status from offer_campaigns where id=?",
                                String.class,
                                campaign.id()))
                .isEqualTo("ACTIVE");
        changeCampaignStatus(owner, campaign.id(), CampaignStatus.PAUSED);
        profiles.updateProfileStatus(owner.profileId(), ProfileStatus.SUSPENDED);
        problem(request("PATCH", path, Map.of("status", "ACTIVE"), owner.access()), 401);
    }

    private void stopped(long campaignId, String state) {
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () -> {
                            assertThat(
                                            jdbc.queryForObject(
                                                    "select status from offer_campaigns where id=?",
                                                    String.class,
                                                    campaignId))
                                    .isEqualTo(state);
                            assertThat(
                                            jdbc.queryForObject(
                                                    "select count(*) from affiliate_participations"
                                                        + " where campaign_id=? and active=true",
                                                    Integer.class,
                                                    campaignId))
                                    .isZero();
                        });
    }
}
