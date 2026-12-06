package ma.youcode.affiliatlink.auth;

import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.support.HttpApiSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.web.FilterChainProxy;
import static org.assertj.core.api.Assertions.assertThat;

/** Ordered real-HTTP demonstration; only labels and status codes reach stdout. */
class SecurityDemoIT extends HttpApiSupport {
    @Autowired FilterChainProxy securityFilters;

    @Test void loginJwtRefusalsRefreshAndLogoutInOneSession() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        var registration = request("POST", "/api/publishers", Map.of("email", email, "password", password,
                "firstName", "Demo", "lastName", "Publisher", "niche", "TECH", "country", "MA"), null);
        observed("registration (isolated database)", registration, 201);
        long profileId = json.readTree(registration.body()).get("id").asLong();
        // Fixture setup only: never activates a profile in the user's database.
        profiles.updateProfileStatus(profileId, ProfileStatus.ACTIVE);

        var login = request("POST", "/api/auth/login", Map.of("email", email, "password", password), null);
        observed("login", login, 200);
        var initial = json.readTree(login.body());
        observed("GET offres with access", request("GET", "/api/offres", null,
                initial.get("accessToken").asText()), 200);
        observed("GET offres without access", request("GET", "/api/offres", null, null), 401);
        observed("GET publishers with Publisher", request("GET", "/api/publishers", null,
                initial.get("accessToken").asText()), 403);

        var renewed = request("POST", "/api/auth/refresh", Map.of("refreshToken",
                initial.get("refreshToken").asText()), null);
        observed("refresh", renewed, 200);
        var replacement = json.readTree(renewed.body());
        String access = replacement.get("accessToken").asText();
        String refresh = replacement.get("refreshToken").asText();
        observed("GET offres with renewed access", request("GET", "/api/offres", null, access), 200);
        observed("old refresh replay", request("POST", "/api/auth/refresh", Map.of("refreshToken",
                initial.get("refreshToken").asText()), null), 401);
        observed("logout", request("POST", "/api/auth/logout", Map.of("refreshToken", refresh), null), 204);
        observed("access after logout", request("GET", "/api/offres", null, access), 401);
        observed("refresh after logout", request("POST", "/api/auth/refresh",
                Map.of("refreshToken", refresh), null), 401);

        assertThat(securityFilters.getFilterChains()).hasSize(1);
        Files.write(Path.of("target/security-runtime-filter-chain.txt"), securityFilters.getFilterChains().get(0)
                .getFilters().stream().map(filter -> filter.getClass().getSimpleName()).toList());
    }

    private void observed(String step, HttpResponse<String> response, int expected) {
        System.out.printf("DEMO | %s | HTTP %d%n", step, response.statusCode());
        assertThat(response.statusCode()).as(step).isEqualTo(expected);
        if (expected == 401 || expected == 403) problem(response, expected);
    }
}
