package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

class PostbackIT extends AffiliateHttpSupport {
    @Test
    void replayReturnsExistingConversionBeforeCheckingAnExpiredClick() throws Exception {
        // Arrange
        var advertiser = account(Role.ADVERTISER);
        var campaign = campaign(advertiser, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        // Act
        var created = body(postback(advertiser, click, "CMD-1001", "SALE", null), 201);
        jdbc.update(
                "update affiliate_clicks set created_at=? where id=?",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(31),
                click);
        var replay = body(postback(advertiser, click, "CMD-1001", "SALE", null), 200);
        // Assert
        assertThat(replay.get("id").asLong()).isEqualTo(created.get("id").asLong());
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_conversions where advertiser_id=?",
                                Integer.class,
                                advertiser.profileId()))
                .isEqualTo(1);
    }

    @Test
    void refusesUnknownForeignExpiredAndIncompatibleClicksAndInvalidBodies() throws Exception {
        // Arrange
        var advertiser = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(advertiser, "CPA_FIXED", "1000", "50");
        var click = click(join(publisher, campaign).get("code").asText());
        // Act / Assert
        assertThat(postback(advertiser, UUID.randomUUID(), "UNKNOWN", "SALE", null).statusCode())
                .isEqualTo(404);
        problem(postback(other, click, "FOREIGN", "SALE", null), 403);
        problem(postback(publisher, click, "WRONG-ROLE", "SALE", null), 403);
        problem(request("POST", "/api/v1/postbacks", Map.of(), null), 401);
        assertThat(postback(advertiser, click, "WRONG-TYPE", "SIGNUP", null).statusCode())
                .isEqualTo(409);
        assertThat(request("POST", "/api/v1/postbacks", Map.of(), advertiser.access()).statusCode())
                .isEqualTo(400);
        jdbc.update(
                "update affiliate_clicks set created_at=? where id=?",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(31),
                click);
        assertThat(postback(advertiser, click, "EXPIRED", "SALE", null).statusCode())
                .isEqualTo(409);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_conversions where advertiser_id=?",
                                Integer.class,
                                advertiser.profileId()))
                .isZero();
    }

    @Test
    void concurrentDuplicateCreatesExactlyOneConversion() throws Exception {
        // Arrange
        var advertiser = account(Role.ADVERTISER);
        var campaign = campaign(advertiser, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        // Act
        var statuses =
                parallel(
                        () -> postback(advertiser, click, "SAME", "SALE", null).statusCode(),
                        () -> postback(advertiser, click, "SAME", "SALE", null).statusCode());
        // Assert
        assertThat(statuses).containsExactlyInAnyOrder(201, 200);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_conversions where advertiser_id=?",
                                Integer.class,
                                advertiser.profileId()))
                .isEqualTo(1);
    }

    @Test
    void sameOrderNumberIsIndependentBetweenAdvertisers() throws Exception {
        // Arrange
        var first = account(Role.ADVERTISER);
        var second = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var firstCampaign = campaign(first, "CPA_FIXED", "1000", "50");
        var secondCampaign = campaign(second, "CPA_FIXED", "1000", "50");
        var firstClick = click(join(publisher, firstCampaign).get("code").asText());
        var secondClick = click(join(publisher, secondCampaign).get("code").asText());
        // Act / Assert
        body(postback(first, firstClick, "CMD-1001", "SALE", null), 201);
        body(postback(second, secondClick, "CMD-1001", "SALE", null), 201);
        body(postback(first, firstClick, "CMD-1001", "SALE", null), 200);
    }
}
