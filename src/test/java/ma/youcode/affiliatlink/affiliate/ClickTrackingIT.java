package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.offer.dto.UpdateCampaignStatusRequest;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

class ClickTrackingIT extends AffiliateHttpSupport {
    @Test
    void public302ContainsFreshUuidAndStoresOnlyHashWithTenMinuteDeduplication() throws Exception {
        // Arrange
        var campaign = campaign(account(Role.ADVERTISER), "CPA_FIXED", "1000", "50");
        var participation = join(account(Role.PUBLISHER), campaign);
        var path = "/r/" + participation.get("code").asText();
        // Act
        var first = request("GET", path, null, null);
        var repeated = request("GET", path, null, null);
        // Assert
        assertThat(first.statusCode()).isEqualTo(302);
        assertThat(repeated.statusCode()).isEqualTo(302);
        String firstLocation = first.headers().firstValue("Location").orElseThrow();
        String secondLocation = repeated.headers().firstValue("Location").orElseThrow();
        assertThat(firstLocation)
                .startsWith("https://example.test/offer?source=affiliate&aff_click_id=");
        assertThat(
                        UUID.fromString(
                                firstLocation.substring(
                                        firstLocation.indexOf("aff_click_id=") + 13)))
                .isNotEqualTo(
                        UUID.fromString(
                                secondLocation.substring(
                                        secondLocation.indexOf("aff_click_id=") + 13)));
        var flags =
                jdbc.queryForList(
                        "select billable from affiliate_clicks where participation_id=? order by"
                            + " created_at",
                        Boolean.class,
                        participation.get("id").asLong());
        assertThat(flags).containsExactly(true, false);
        assertThat(
                        jdbc.queryForList(
                                "select ip_hash from affiliate_clicks where participation_id=?",
                                String.class,
                                participation.get("id").asLong()))
                .allSatisfy(hash -> assertThat(hash).matches("[0-9a-f]{64}"));
        // Arrange a first click fifteen minutes earlier; no real-time sleep.
        jdbc.update(
                "update affiliate_clicks set created_at=? where participation_id=? and"
                    + " billable=true",
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(15),
                participation.get("id").asLong());
        // Act / Assert
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(302);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_clicks where participation_id=? and"
                                    + " billable=true",
                                Integer.class,
                                participation.get("id").asLong()))
                .isEqualTo(2);
    }

    @Test
    void unknownAndPausedLinksReturn404WithoutRecordingAnyClick() throws Exception {
        // Arrange
        var campaign = campaign(account(Role.ADVERTISER), "CPL", "1000", "20");
        var participation = join(account(Role.PUBLISHER), campaign);
        campaigns.updateCampaignStatus(
                campaign.id(), new UpdateCampaignStatusRequest(CampaignStatus.PAUSED));
        // Act / Assert
        assertThat(request("GET", "/r/unknown", null, null).statusCode()).isEqualTo(404);
        assertThat(
                        request("GET", "/r/" + participation.get("code").asText(), null, null)
                                .statusCode())
                .isEqualTo(404);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_clicks where participation_id=?",
                                Integer.class,
                                participation.get("id").asLong()))
                .isZero();
    }

    @Test
    void concurrentClicksFromOneConnectionAreBothRecordedWithOneBillableClick() throws Exception {
        // Arrange
        var campaign = campaign(account(Role.ADVERTISER), "CPA_FIXED", "1000", "50");
        var participation = join(account(Role.PUBLISHER), campaign);
        var path = "/r/" + participation.get("code").asText();
        // Act
        var statuses =
                parallel(
                        () -> request("GET", path, null, null).statusCode(),
                        () -> request("GET", path, null, null).statusCode());
        // Assert
        assertThat(statuses).containsExactly(302, 302);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_clicks where participation_id=?",
                                Integer.class,
                                participation.get("id").asLong()))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_clicks where participation_id=? and"
                                    + " billable=true",
                                Integer.class,
                                participation.get("id").asLong()))
                .isEqualTo(1);
    }
}
