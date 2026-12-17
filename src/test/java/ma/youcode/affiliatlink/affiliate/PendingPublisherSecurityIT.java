package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

class PendingPublisherSecurityIT extends AffiliateHttpSupport {
    @Test
    void pendingJwtGets409OnlyOnParticipationAndWorksNormallyAfterActivation() throws Exception {
        // Arrange
        var advertiser = account(Role.ADVERTISER);
        var campaign = campaign(advertiser, "CPA_FIXED", "1000", "50");
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        var registration =
                body(
                        request(
                                "POST",
                                "/api/publishers",
                                Map.of(
                                        "email",
                                        email,
                                        "password",
                                        password,
                                        "firstName",
                                        "Nora",
                                        "lastName",
                                        "Test",
                                        "niche",
                                        "TECH",
                                        "country",
                                        "MA"),
                                null),
                        201);
        long publisherId = registration.get("id").asLong();
        // Act
        var pair =
                body(
                        request(
                                "POST",
                                "/api/auth/login",
                                Map.of("email", email, "password", password),
                                null),
                        200);
        String token = pair.get("accessToken").asText();
        String route = "/api/v1/campaigns/" + campaign.id() + "/participations";
        // Assert
        assertThat(request("POST", route, null, token).statusCode()).isEqualTo(409);
        problem(request("POST", route, null, null), 401);
        problem(request("POST", route, null, "invalid"), 401);
        problem(request("POST", route, null, advertiser.access()), 403);
        for (String path :
                new String[] {
                    "/api/offres", "/api/publishers", "/api/v1/publishers/me/performances"
                }) problem(request("GET", path, null, token), 401);
        problem(request("POST", "/api/v1/postbacks", Map.of(), token), 401);
        problem(
                request(
                        "POST",
                        "/api/auth/refresh",
                        Map.of("refreshToken", pair.get("refreshToken").asText()),
                        null),
                401);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_participations where"
                                    + " publisher_id=?",
                                Integer.class,
                                publisherId))
                .isZero();
        // Activate the same publisher: its signed, session-bound JWT now has regular publisher
        // access.
        profiles.updateProfileStatus(publisherId, ProfileStatus.ACTIVE);
        assertThat(request("POST", route, null, token).statusCode()).isEqualTo(201);
        assertThat(request("GET", "/api/offres", null, token).statusCode()).isEqualTo(200);
        // Suspension must revoke the exception as well as all normal accesses.
        profiles.updateProfileStatus(publisherId, ProfileStatus.SUSPENDED);
        problem(request("POST", route, null, token), 401);
        problem(request("GET", "/api/offres", null, token), 401);
        problem(
                request(
                        "POST",
                        "/api/auth/login",
                        Map.of("email", email, "password", password),
                        null),
                401);
        problem(
                request(
                        "POST",
                        "/api/auth/refresh",
                        Map.of("refreshToken", pair.get("refreshToken").asText()),
                        null),
                401);
    }
}
