package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

class PerformanceIT extends AffiliateHttpSupport {
    @Test
    void officialTotalsStayCorrectWithTwoSalesOnTheSameClick() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        String code = join(publisher, campaign).get("code").asText();
        var firstClick = click(code);
        click(code);
        jdbc.update(
                "update affiliate_clicks set created_at=? where id=?",
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(15),
                firstClick);
        click(code);
        long approved = saleCommission(owner, firstClick, "CMD-1001");
        long rejected = saleCommission(owner, firstClick, "CMD-1002");
        body(
                request(
                        "PATCH",
                        "/api/v1/commissions/" + approved + "/validate",
                        null,
                        owner.access()),
                200);
        body(
                request(
                        "PATCH",
                        "/api/v1/commissions/" + rejected + "/reject",
                        Map.of("reason", "commande annulée"),
                        owner.access()),
                200);
        // Act
        var page =
                body(
                        request(
                                "GET",
                                "/api/v1/publishers/me/performances?size=1",
                                null,
                                publisher.access()),
                        200);
        var metrics = page.get("content").get(0).get("metrics");
        var advertiser =
                body(
                        request(
                                "GET",
                                "/api/v1/advertisers/me/campaigns/"
                                        + campaign.id()
                                        + "/performances",
                                null,
                                owner.access()),
                        200);
        // Assert: separate aggregates must not multiply rows in joins.
        assertThat(metrics.get("totalClicks").asLong()).isEqualTo(3);
        assertThat(metrics.get("billableClicks").asLong()).isEqualTo(2);
        assertThat(metrics.get("nonBillableClicks").asLong()).isEqualTo(1);
        assertThat(metrics.get("conversions").asLong()).isEqualTo(2);
        assertThat(metrics.get("validatedEarnings").decimalValue()).isEqualByComparingTo("50");
        assertThat(metrics.get("pendingEarnings").decimalValue()).isZero();
        assertThat(metrics.get("rejectedAmount").decimalValue()).isEqualByComparingTo("50");
        assertThat(advertiser.get("committedBudget").decimalValue()).isEqualByComparingTo("50");
        assertThat(advertiser.get("remainingBudget").decimalValue()).isEqualByComparingTo("950");
        assertThat(advertiser.get("metrics")).isEqualTo(metrics);
        var first =
                body(
                        request(
                                "GET",
                                "/api/v1/publishers/me/commissions?size=1",
                                null,
                                publisher.access()),
                        200);
        var second =
                body(
                        request(
                                "GET",
                                "/api/v1/publishers/me/commissions?size=1&page=1",
                                null,
                                publisher.access()),
                        200);
        assertThat(first.get("totalElements").asLong()).isEqualTo(2);
        assertThat(first.get("content").get(0).get("id").asLong()).isEqualTo(approved);
        assertThat(second.get("content").get(0).get("id").asLong()).isEqualTo(rejected);
        var refused =
                body(
                        request(
                                "GET",
                                "/api/v1/publishers/me/commissions?status=REFUSEE",
                                null,
                                publisher.access()),
                        200);
        assertThat(refused.get("content").get(0).get("rejectionReason").asText())
                .isEqualTo("commande annulée");
        assertThat(
                        body(
                                        request(
                                                "GET",
                                                "/api/v1/advertisers/me/performances?size=1",
                                                null,
                                                owner.access()),
                                        200)
                                .get("totalElements")
                                .asLong())
                .isEqualTo(1);
    }

    @Test
    void rolesAndOwnershipIsolateMetricsAndHistoryAndPaginationIsBounded() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var stranger = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        saleCommission(owner, click(join(publisher, campaign).get("code").asText()), "PRIVATE");
        String path = "/api/v1/advertisers/me/campaigns/" + campaign.id();
        // Act / Assert
        problem(request("GET", path + "/performances", null, null), 401);
        problem(request("GET", path + "/performances", null, publisher.access()), 403);
        problem(request("GET", path + "/performances", null, other.access()), 403);
        problem(request("GET", path + "/commissions", null, other.access()), 403);
        assertThat(
                        body(
                                        request(
                                                "GET",
                                                "/api/v1/publishers/me/commissions",
                                                null,
                                                stranger.access()),
                                        200)
                                .get("totalElements")
                                .asLong())
                .isZero();
        assertThat(
                        body(
                                        request(
                                                "GET",
                                                "/api/v1/advertisers/me/performances",
                                                null,
                                                other.access()),
                                        200)
                                .get("totalElements")
                                .asLong())
                .isZero();
        for (String query : new String[] {"?size=0", "?size=101", "?page=-1", "?status=UNKNOWN"})
            assertThat(
                            request(
                                            "GET",
                                            "/api/v1/publishers/me/commissions" + query,
                                            null,
                                            publisher.access())
                                    .statusCode())
                    .isEqualTo(400);
    }
}
