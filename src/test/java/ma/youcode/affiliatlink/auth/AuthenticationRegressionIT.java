package ma.youcode.affiliatlink.auth;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.support.HttpApiSupport;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AuthenticationRegressionIT extends HttpApiSupport {
    @Test
    void bothRegistrationRoutesCreatePendingAccountsWithHashedPasswordsAndEnforceLoginState() throws Exception {
        for (Role role : List.of(Role.ADVERTISER, Role.PUBLISHER)) {
            String email = UUID.randomUUID() + "@example.test";
            String password = UUID.randomUUID().toString();
            Object body = role == Role.ADVERTISER
                    ? Map.of("email", email, "password", password, "companyName", "Test", "sector", "Technology")
                    : Map.of("email", email, "password", password, "firstName", "Test", "lastName", "Publisher", "niche", "TECH", "country", "MA");
            String route = role == Role.ADVERTISER ? "/api/advertisers" : "/api/publishers";
            var response = request("POST", route, body, null);
            assertThat(response.statusCode()).isEqualTo(201);
            var registered = json.readTree(response.body());
            assertThat(registered.get("status").asText()).isEqualTo("PENDING");
            assertThat(registered.has("password") || registered.has("passwordHash") || registered.has("accessToken")).isFalse();
            var account = accounts.findByLoginEmail(email).orElseThrow();
            assertThat(account.getRole()).isEqualTo(role);
            assertThat(account.getProfileId()).isEqualTo(registered.get("id").asLong());
            assertThat(passwords.matches(password, account.getPasswordHash())).isTrue();
            assertThat(account.getPasswordHash().equals(password)).isFalse();
            var pendingLogin = request("POST", "/api/auth/login", Map.of("email", email, "password", password), null);
            if (role == Role.ADVERTISER) {
                problem(pendingLogin, 401);
            } else {
                // Authorized US1 change: PENDING publishers receive a participation-only access JWT.
                assertThat(pendingLogin.statusCode()).isEqualTo(200);
                var limitedPair = json.readTree(pendingLogin.body());
                problem(request("GET", "/api/offres", null, limitedPair.get("accessToken").asText()), 401);
                problem(request("POST", "/api/auth/refresh", Map.of("refreshToken", limitedPair.get("refreshToken").asText()), null), 401);
            }
            profiles.updateProfileStatus(account.getProfileId(), ProfileStatus.ACTIVE);
            var login = request("POST", "/api/auth/login", Map.of("email", email, "password", password), null);
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(login.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
            problem(request("POST", "/api/auth/login", Map.of("email", email, "password", UUID.randomUUID().toString()), null), 401);
            jdbc.update("update auth_accounts set enabled = false where id = ?", account.getId());
            problem(request("POST", "/api/auth/login", Map.of("email", email, "password", password), null), 401);
            assertThat(request("POST", route, body, null).statusCode()).isEqualTo(409);
        }
        assertThat(request("POST", "/api/advertisers", Map.of("email", "invalid"), null).statusCode()).isEqualTo(400);
    }

    @Test
    void accountCreationFailureRollsBackTheAlreadyInsertedProfile() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        accounts.save(new AuthAccount(email, passwords.encode(UUID.randomUUID().toString()), Role.ADMIN, null));
        var response = request("POST", "/api/advertisers", Map.of("email", email,
                "password", UUID.randomUUID().toString(), "companyName", "Rollback test", "sector", "Technology"), null);
        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(jdbc.queryForObject("select count(*) from profile_profiles where email = ?", Long.class, email)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from auth_accounts where login_email = ?", Long.class, email)).isEqualTo(1L);
    }

    @Test
    void rotatedAccessWorksAndConsumedRefreshCannotBeUsedAgain() throws Exception {
        var initial = account(Role.ADMIN);
        var response = request("POST", "/api/auth/refresh", Map.of("refreshToken", initial.refresh()), null);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        var pair = json.readTree(response.body());
        assertThat(pair.get("refreshToken").asText().equals(initial.refresh())).isFalse();
        String access = pair.get("accessToken").asText();
        assertThat(request("GET", "/api/offres", null, access).statusCode()).isEqualTo(200);
        problem(request("GET", "/api/offres", null, initial.access()), 401);
        problem(request("POST", "/api/auth/refresh", Map.of("refreshToken", initial.refresh()), null), 401);
        // Existing local policy: replay rejects the old row, without revoking its replacement.
        assertThat(request("GET", "/api/offres", null, access).statusCode()).isEqualTo(200);
    }

    @Test
    void concurrentRefreshConsumesTheProofExactlyOnce() throws Exception {
        var initial = account(Role.ADMIN);
        var start = new java.util.concurrent.CyclicBarrier(2);
        var first = renew(initial.refresh(), start);
        var second = renew(initial.refresh(), start);
        var responses = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        assertThat(responses.stream().map(HttpResponse::statusCode).sorted().toList()).containsExactly(200, 401);
        assertThat(jdbc.queryForObject("select count(*) from auth_refresh_sessions where account_id = ? and revoked_at is null",
                Long.class, initial.accountId())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from auth_refresh_sessions where account_id = ? and revoked_at is not null",
                Long.class, initial.accountId())).isEqualTo(1L);
        String access = json.readTree(responses.stream().filter(r -> r.statusCode() == 200).findFirst().orElseThrow().body())
                .get("accessToken").asText();
        assertThat(request("GET", "/api/offres", null, access).statusCode()).isEqualTo(200);
    }

    @Test
    void expiredDatabaseSessionRejectsRefreshAndStillFreshAccess() throws Exception {
        var initial = account(Role.ADMIN);
        jdbc.update("update auth_refresh_sessions set expires_at = current_timestamp - interval '1 second' where account_id = ?", initial.accountId());
        problem(request("POST", "/api/auth/refresh", Map.of("refreshToken", initial.refresh()), null), 401);
        problem(request("GET", "/api/offres", null, initial.access()), 401);
    }

    private CompletableFuture<HttpResponse<String>> renew(String proof, java.util.concurrent.CyclicBarrier start) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                start.await(10, TimeUnit.SECONDS);
                return request("POST", "/api/auth/refresh", Map.of("refreshToken", proof), null);
            } catch (Exception exception) {
                throw new CompletionException(exception);
            }
        });
    }
}
