package ma.youcode.affiliatlink.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import ma.youcode.affiliatlink.config.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LogoutIT {
    @LocalServerPort int port;
    @Autowired AuthAccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    @Autowired JsonMapper json;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void logoutRevokesOnlyPresentedSessionAndIsIdempotent() throws Exception {
        String password = UUID.randomUUID().toString();
        String email = UUID.randomUUID() + "@example.test";
        accounts.save(new AuthAccount(email, passwords.encode(password), Role.ADMIN, null));
        var first = json.readTree(post("login", Map.of("email", email, "password", password)).body());
        var second = json.readTree(post("login", Map.of("email", email, "password", password)).body());
        String firstRefresh = first.get("refreshToken").asText();
        String secondRefresh = second.get("refreshToken").asText();

        assertThat(post("logout", Map.of("refreshToken", firstRefresh)).statusCode()).isEqualTo(204);
        assertThat(post("logout", Map.of("refreshToken", firstRefresh)).statusCode()).isEqualTo(204);
        assertThat(getOffers(first.get("accessToken").asText()).statusCode()).isEqualTo(401);
        assertThat(getOffers(second.get("accessToken").asText()).statusCode()).isEqualTo(200);
        var refused = post("refresh", Map.of("refreshToken", firstRefresh));
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(json.readTree(refused.body()).has("accessToken")).isFalse();
        var rotated = post("refresh", Map.of("refreshToken", secondRefresh));
        assertThat(rotated.statusCode()).isEqualTo(200);
        assertThat(post("refresh", Map.of("refreshToken", secondRefresh)).statusCode()).isEqualTo(401);
    }

    @Test
    void unknownAndMalformedProofsAreRefused() throws Exception {
        byte[] unknown = new byte[32];
        new java.security.SecureRandom().nextBytes(unknown);
        String proof = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(unknown);
        assertThat(post("logout", Map.of("refreshToken", proof)).statusCode()).isEqualTo(401);
        assertThat(post("logout", Map.of("refreshToken", UUID.randomUUID().toString())).statusCode()).isEqualTo(401);
        assertThat(post("logout", Map.of("refreshToken", "")).statusCode()).isEqualTo(400);
    }

    private HttpResponse<String> post(String route, Map<String, String> body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/" + route))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getOffers(String access) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/offres"))
                .header("Authorization", "Bearer " + access).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
}
