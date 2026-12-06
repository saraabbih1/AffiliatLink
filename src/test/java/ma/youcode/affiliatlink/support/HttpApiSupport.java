package ma.youcode.affiliatlink.support;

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
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.profile.services.ProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
public abstract class HttpApiSupport {
    @LocalServerPort protected int port;
    @Autowired protected AuthAccountRepository accounts;
    @Autowired protected PasswordEncoder passwords;
    @Autowired protected ProfileService profiles;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected JsonMapper json;
    private final HttpClient client = HttpClient.newHttpClient();

    protected record Session(Long accountId, Long profileId, String access, String refresh) {
        @Override public String toString() { return "Session[REDACTED]"; }
    }

    protected HttpResponse<String> request(String method, String route, Object body, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + route))
                .timeout(java.time.Duration.ofSeconds(20)).header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    protected Session account(Role role) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        Long profileId = null;
        if (role == Role.ADMIN) {
            accounts.save(new AuthAccount(email, passwords.encode(password), role, null));
        } else {
            Object body = role == Role.ADVERTISER
                    ? Map.of("email", email, "password", password, "companyName", "Test advertiser", "sector", "Technology")
                    : Map.of("email", email, "password", password, "firstName", "Test", "lastName", "Publisher", "niche", "TECH", "country", "MA");
            var registered = request("POST", role == Role.ADVERTISER ? "/api/advertisers" : "/api/publishers", body, null);
            assertThat(registered.statusCode()).isEqualTo(201);
            profileId = json.readTree(registered.body()).get("id").asLong();
            profiles.updateProfileStatus(profileId, ProfileStatus.ACTIVE);
        }
        var login = request("POST", "/api/auth/login", Map.of("email", email, "password", password), null);
        assertThat(login.statusCode()).isEqualTo(200);
        JsonNode pair = json.readTree(login.body());
        Long accountId = accounts.findByLoginEmail(email).orElseThrow().getId();
        return new Session(accountId, profileId, pair.get("accessToken").asText(), pair.get("refreshToken").asText());
    }

    protected void problem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).isEqualTo(status);
        var body = json.readTree(response.body());
        assertThat(body.get("status").asInt()).isEqualTo(status);
        assertThat(body.get("title").asText()).isEqualTo(status == 401 ? "Unauthorized" : "Forbidden");
        assertThat(body.get("detail").asText().isBlank()).isFalse();
        assertThat(body.has("accessToken") || body.has("refreshToken")).isFalse();
    }
}
