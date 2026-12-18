package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;

import org.junit.jupiter.api.Test;

import java.util.Map;

class CommissionDecisionIT extends AffiliateHttpSupport {
    @Test
    void validatesThenRefusesWithReasonAndReturnsMoneyToTheBudget() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        long first = saleCommission(owner, click, "CMD-1001");
        long second = saleCommission(owner, click, "CMD-1002");
        // Act
        var approved =
                body(
                        request(
                                "PATCH",
                                route(first),
                                Map.of("decision", "VALIDER"),
                                owner.access()),
                        200);
        var rejected =
                body(
                        request(
                                "PATCH",
                                route(second),
                                Map.of("decision", "REFUSER", "motif", "commande annulée"),
                                owner.access()),
                        200);
        // Assert
        assertThat(approved.get("status").asText()).isEqualTo("VALIDEE");
        assertThat(rejected.get("status").asText()).isEqualTo("REFUSEE");
        assertThat(rejected.get("rejectionReason").asText()).isEqualTo("commande annulée");
        assertThat(budgetCommitted(campaign.id())).isEqualByComparingTo("50");
        assertThat(request("PATCH", route(second) + "/validate", null, owner.access()).statusCode())
                .isEqualTo(409);
        assertThat(
                        request(
                                        "PATCH",
                                        route(first) + "/reject",
                                        Map.of("reason", "autre"),
                                        owner.access())
                                .statusCode())
                .isEqualTo(409);
    }

    @Test
    void rejectsWrongRoleForeignOwnerAbsentReasonAndUnknownCommission() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var other = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        long commission =
                saleCommission(
                        owner, click(join(publisher, campaign).get("code").asText()), "SECURITY");
        // Act / Assert
        problem(request("PATCH", route(commission) + "/validate", null, null), 401);
        problem(request("PATCH", route(commission) + "/validate", null, publisher.access()), 403);
        problem(
                request(
                        "PATCH",
                        route(commission) + "/reject",
                        Map.of("reason", "annulée"),
                        other.access()),
                403);
        assertThat(
                        request("PATCH", route(commission) + "/reject", Map.of(), owner.access())
                                .statusCode())
                .isEqualTo(400);
        assertThat(
                        request(
                                        "PATCH",
                                        route(commission),
                                        Map.of("decision", "REFUSER", "motif", "   "),
                                        owner.access())
                                .statusCode())
                .isEqualTo(400);
        assertThat(
                        request("PATCH", route(Long.MAX_VALUE) + "/validate", null, owner.access())
                                .statusCode())
                .isEqualTo(404);
        assertThat(
                        jdbc.queryForObject(
                                "select status from affiliate_commissions where id=?",
                                String.class,
                                commission))
                .isEqualTo("EN_ATTENTE");
    }

    @Test
    void concurrentOppositeDecisionsAreTerminalAndNeverRefundTwice() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        long commission =
                saleCommission(
                        owner,
                        click(join(account(Role.PUBLISHER), campaign).get("code").asText()),
                        "RACE");
        // Act
        var statuses =
                parallel(
                        () ->
                                request(
                                                "PATCH",
                                                route(commission) + "/validate",
                                                null,
                                                owner.access())
                                        .statusCode(),
                        () ->
                                request(
                                                "PATCH",
                                                route(commission) + "/reject",
                                                Map.of("reason", "annulée"),
                                                owner.access())
                                        .statusCode());
        // Assert
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        String state =
                jdbc.queryForObject(
                        "select status from affiliate_commissions where id=?",
                        String.class,
                        commission);
        assertThat(state).isIn("VALIDEE", "REFUSEE");
        assertThat(budgetCommitted(campaign.id()))
                .isEqualByComparingTo(state.equals("REFUSEE") ? "0" : "50");
    }

    private String route(long id) {
        return "/api/v1/commissions/" + id;
    }
}
