package ma.youcode.affiliatlink.auth;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import javax.crypto.spec.SecretKeySpec;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.support.HttpApiSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import static org.assertj.core.api.Assertions.assertThat;

class SecurityIT extends HttpApiSupport {
    @Value("${AUTH_JWT_SECRET}") String secret;

    @Test
    void publisherCatalogueIs200MissingToken401AndAdminList403() throws Exception {
        var publisher = account(Role.PUBLISHER);
        assertThat(request("GET", "/api/offres", null, publisher.access()).statusCode()).isEqualTo(200);
        problem(request("GET", "/api/offres", null, null), 401);
        problem(request("GET", "/api/publishers", null, publisher.access()), 403);
        problem(request("GET", "/api/offres", null, publisher.refresh()), 401);
    }

    @Test
    void adminAloneMayChangeProfileStatusAndDenialsDoNotMutate() throws Exception {
        var publisher = account(Role.PUBLISHER);
        var advertiser = account(Role.ADVERTISER);
        String route = "/api/admin/profiles/" + publisher.profileId() + "/status";
        var body = Map.of("status", "SUSPENDED");
        problem(request("PATCH", route, body, null), 401);
        problem(request("PATCH", route, body, publisher.access()), 403);
        problem(request("PATCH", route, body, advertiser.access()), 403);
        assertThat(jdbc.queryForObject("select status from profile_profiles where id = ?", String.class, publisher.profileId())).isEqualTo("ACTIVE");
        var admin = account(Role.ADMIN);
        assertThat(request("PATCH", route, body, admin.access()).statusCode()).isEqualTo(204);
        problem(request("GET", "/api/offres", null, publisher.access()), 401);
        assertThat(request("GET", "/api/publishers", null, admin.access()).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/api/offres", null, advertiser.access()).statusCode()).isEqualTo(200);
        problem(request("GET", "/api/not-declared", null, admin.access()), 403);
    }

    @Test
    void decoderRejectsMissingOrIncorrectClaimsAndExpiredJwt() throws Exception {
        var admin = account(Role.ADMIN);
        List<Consumer<JwtClaimsSet.Builder>> invalid = List.of(
                b -> b.issuer("incorrect"), b -> b.audience(List.of("incorrect")),
                b -> b.claim("token_use", "refresh"), b -> b.claims(c -> c.remove("iss")),
                b -> b.claims(c -> c.remove("aud")), b -> b.claims(c -> c.remove("token_use")),
                b -> b.expiresAt(Instant.now().minusSeconds(120)), b -> b.claims(c -> c.remove("exp")),
                b -> b.claim("sid", Long.MAX_VALUE), b -> b.claim("role", "PUBLISHER"),
                b -> b.claim("profileId", Long.MAX_VALUE));
        for (var mutation : invalid) {
            String token = signed(admin, mutation, Base64.getDecoder().decode(secret), MacAlgorithm.HS256);
            problem(request("GET", "/api/offres", null, token), 401);
        }
    }

    @Test
    void signatureAlgorithmAndMalformedTokensAreValidatedByRealDecoder() throws Exception {
        var admin = account(Role.ADMIN);
        byte[] otherKey = new byte[64];
        new java.security.SecureRandom().nextBytes(otherKey);
        problem(request("GET", "/api/offres", null, signed(admin, b -> {}, otherKey, MacAlgorithm.HS256)), 401);
        problem(request("GET", "/api/offres", null, signed(admin, b -> {}, otherKey, MacAlgorithm.HS512)), 401);
        problem(request("GET", "/api/offres", null, UUID.randomUUID().toString()), 401);
    }

    @Test
    void logoutRejectsAccessAndRefreshWhileOtherSessionRemainsUsable() throws Exception {
        var first = account(Role.ADMIN);
        var second = account(Role.ADMIN);
        assertThat(request("POST", "/api/auth/logout", Map.of("refreshToken", first.refresh()), null).statusCode()).isEqualTo(204);
        problem(request("GET", "/api/offres", null, first.access()), 401);
        problem(request("POST", "/api/auth/refresh", Map.of("refreshToken", first.refresh()), null), 401);
        assertThat(request("GET", "/api/offres", null, second.access()).statusCode()).isEqualTo(200);
    }

    @Test
    void disabledAccountIsCheckedOnEveryRequest() throws Exception {
        var admin = account(Role.ADMIN);
        jdbc.update("update auth_accounts set enabled = false where id = ?", admin.accountId());
        problem(request("GET", "/api/offres", null, admin.access()), 401);
        problem(request("POST", "/api/auth/refresh", Map.of("refreshToken", admin.refresh()), null), 401);
    }

    private String signed(Session session, Consumer<JwtClaimsSet.Builder> mutation, byte[] key, MacAlgorithm algorithm) {
        var original = json.readTree(new String(Base64.getUrlDecoder().decode(session.access().split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8));
        var claims = JwtClaimsSet.builder().subject(session.accountId().toString()).issuer("affiliatlink")
                .audience(List.of("affiliatlink-api")).issuedAt(Instant.now().minusSeconds(300))
                .expiresAt(Instant.now().plusSeconds(300)).claim("token_use", "access")
                .claim("role", "ADMIN").claim("sid", original.get("sid").asLong());
        mutation.accept(claims);
        var encoder = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256")).algorithm(algorithm).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(algorithm).build(), claims.build())).getTokenValue();
    }
}
