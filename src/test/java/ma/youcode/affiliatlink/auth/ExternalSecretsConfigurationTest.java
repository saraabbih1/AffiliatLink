package ma.youcode.affiliatlink.auth;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ExternalSecretsConfigurationTest {
    @Test void databasePasswordIsExternalWithoutCommittedFallback() throws Exception {
        String application = Files.readString(Path.of("src/main/resources/application.yaml"));
        String compose = Files.readString(Path.of("compose.yaml"));
        assertThat(application.contains("password: ${DB_PASSWORD}")).isTrue();
        assertThat(application.contains("${DB_PASSWORD:")).isFalse();
        assertThat(compose.contains("POSTGRES_PASSWORD: ${DB_PASSWORD:?")).isTrue();
    }
    @Test
    void productionSecretsHaveNoHardcodedFallback() throws Exception {

        String production = Files.readString(
                Path.of("src/main/resources/application-prod.yaml"));

        assertThat(production)
                .contains(
                        "password: ${DB_PASSWORD}",
                        "password: ${SMTP_PASSWORD}",
                        "ip-hash-secret-base64: ${AFFILIATE_IP_HASH_SECRET_BASE64}"
                )
                .doesNotContain(
                        "${DB_PASSWORD:",
                        "${SMTP_PASSWORD:",
                        "${AFFILIATE_IP_HASH_SECRET_BASE64:"
                );
    }

    @Test
    void jwtSecretIsExternalWithoutFallback() throws Exception {

        String jwtConfig = Files.readString(
                Path.of(
                        "src/main/java/ma/youcode/affiliatlink/auth/config/JwtConfig.java"
                ));

        assertThat(jwtConfig)
                .contains("${AUTH_JWT_SECRET}")
                .doesNotContain("${AUTH_JWT_SECRET:");
    }
}
