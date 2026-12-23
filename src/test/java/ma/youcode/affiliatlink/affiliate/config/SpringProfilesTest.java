package ma.youcode.affiliatlink.affiliate.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class SpringProfilesTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner()
                    .withInitializer(
                            new ConfigDataApplicationContextInitializer())
                    .withPropertyValues(
                            "spring.config.location=classpath:/application.yaml"
                    );

    @Test
    void devProfileLoadsDevelopmentConfiguration() {
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    var env = context.getEnvironment();

                    assertThat(env.getActiveProfiles())
                            .contains("dev");

                    assertThat(env.getProperty(
                            "logging.level.ma.youcode.affiliatlink"))
                            .isEqualTo("DEBUG");
                    assertThat(env.getProperty("management.opentelemetry.enabled")).isEqualTo("true");
                });
    }

    @Test
    void testProfileLoadsTestConfiguration() {
        runner.withPropertyValues("spring.profiles.active=test")
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    var env = context.getEnvironment();

                    assertThat(env.getActiveProfiles())
                            .contains("test");

                    assertThat(env.getProperty(
                            "spring.docker.compose.enabled"))
                            .isEqualTo("false");

                    assertThat(env.getProperty(
                            "logging.level.root"))
                            .isEqualTo("WARN");
                    assertThat(env.getProperty("management.opentelemetry.enabled")).isEqualTo("false");
                    assertThat(env.getProperty("management.otlp.metrics.export.enabled")).isEqualTo("false");
                });
    }

    @Test
    void prodProfileUsesExternalDatabaseConfiguration() {
        runner.withPropertyValues(
                "spring.profiles.active=prod",
                "DB_URL=jdbc:postgresql://prod.example.test:5432/affiliate",
                "DB_USERNAME=test-user",
                "DB_PASSWORD=test-password"
        ).run(context -> {
            assertThat(context).hasNotFailed();

            var env = context.getEnvironment();

            assertThat(env.getActiveProfiles())
                    .contains("prod");

            assertThat(env.getProperty("spring.datasource.url"))
                    .isEqualTo(
                            "jdbc:postgresql://prod.example.test:5432/affiliate");

            assertThat(env.getProperty("spring.datasource.password"))
                    .isEqualTo("test-password");

            assertThat(env.getProperty("spring.jpa.show-sql"))
                    .isEqualTo("false");
        });
    }
}
