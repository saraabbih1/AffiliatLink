package ma.youcode.affiliatlink.auth;

import java.util.Map;
import java.util.UUID;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.support.HttpApiSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class PrivacyLoggingIT extends HttpApiSupport {
    @Test void debugBodyLoggingRedactsPersonalFieldsWithoutChangingJson(CapturedOutput output) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        String company = UUID.randomUUID().toString();
        Logger input = (Logger) LoggerFactory.getLogger("org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor");
        Logger result = (Logger) LoggerFactory.getLogger("org.springframework.web.servlet.mvc.method.annotation.HttpEntityMethodProcessor");
        Level previousInput = input.getLevel(), previousResult = result.getLevel();
        try {
            input.setLevel(Level.DEBUG);
            result.setLevel(Level.DEBUG);
            var response = request("POST", "/api/advertisers", Map.of("email", email, "password", password,
                    "companyName", company, "sector", "Technology"), null);
            assertThat(response.statusCode()).isEqualTo(201);
            assertThat(json.readTree(response.body()).get("email").asText().equals(email)).isTrue();
        } finally {
            input.setLevel(previousInput);
            result.setLevel(previousResult);
        }
        String logs = output.getAll();
        assertThat(logs.contains("AdvertiserResponse[REDACTED]")).isTrue();
        assertThat(logs.contains(email) || logs.contains(password) || logs.contains(company)).isFalse();
    }

    @Test void databaseConstraintDiagnosticsDoNotExposeEmailOrPassword(CapturedOutput output) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        accounts.save(new AuthAccount(email, passwords.encode(password), Role.ADMIN, null));
        var response = request("POST", "/api/advertisers", Map.of("email", email, "password", password,
                "companyName", "Rollback test", "sector", "Technology"), null);
        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(output.getAll().contains(email) || output.getAll().contains(password)).isFalse();
    }
}
