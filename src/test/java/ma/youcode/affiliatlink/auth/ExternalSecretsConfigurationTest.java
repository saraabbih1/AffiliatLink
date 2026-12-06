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
}
