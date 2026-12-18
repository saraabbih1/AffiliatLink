
package ma.youcode.affiliatlink.config;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {
    private final String databasePassword = java.util.UUID.randomUUID().toString();

    @Bean
    org.springframework.test.context.DynamicPropertyRegistrar testProperties() {
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        String encoded = java.util.Base64.getEncoder().encodeToString(key);
        return registry -> {
            registry.add("AUTH_JWT_SECRET", () -> encoded);
            registry.add("AFFILIATE_IP_HASH_SECRET_BASE64", () -> encoded);
            registry.add("DB_PASSWORD", () -> databasePassword);
            registry.add("spring.docker.compose.enabled", () -> "false");
        };
    }

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17")
                .withDatabaseName("affiliatlink_test")
                .withUsername("test")
                .withPassword(databasePassword);
    }
}
