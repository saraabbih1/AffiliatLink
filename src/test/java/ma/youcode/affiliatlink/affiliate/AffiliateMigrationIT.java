package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

@Testcontainers
class AffiliateMigrationIT {
    @Container
    static PostgreSQLContainer database =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("affiliate_upgrade")
                    .withUsername("test")
                    .withPassword(UUID.randomUUID().toString());

    @Test
    void upgradesAPopulatedV8DatabaseWithoutChangingHistoricalDataOrChecksums() {
        // Arrange: the real historical schema and populated rows, in a disposable container only.
        Flyway.configure()
                .dataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword())
                .target("8")
                .load()
                .migrate();
        var jdbc =
                new JdbcTemplate(
                        new DriverManagerDataSource(
                                database.getJdbcUrl(),
                                database.getUsername(),
                                database.getPassword()));
        long advertiser =
                jdbc.queryForObject(
                        "insert into profile_profiles(email,status) values"
                                + " ('brand@example.test','ACTIVE') returning id",
                        Long.class);
        jdbc.update(
                "insert into profile_advertisers(profile_id,company_name,sector) values"
                        + " (?,'Existing brand','Technology')",
                advertiser);
        long publisher =
                jdbc.queryForObject(
                        "insert into profile_profiles(email,status) values"
                                + " ('publisher@example.test','ACTIVE') returning id",
                        Long.class);
        jdbc.update(
                "insert into profile_publishers(profile_id,first_name,last_name,niche,country)"
                        + " values (?,'Existing','Publisher','TECH','MA')",
                publisher);
        long account =
                jdbc.queryForObject(
                        "insert into auth_accounts(login_email,password_hash,role,profile_id)"
                                + " values ('brand@example.test','existing-hash','ADVERTISER',?)"
                                + " returning id",
                        Long.class,
                        advertiser);
        jdbc.update(
                "insert into auth_refresh_sessions(account_id,token_hash,expires_at) values (?, ?,"
                        + " CURRENT_TIMESTAMP + interval '1 day')",
                account,
                "a".repeat(64));
        long offer =
                jdbc.queryForObject(
                        "insert into offer_offers(advertiser_id,title,landing_url,niche,created_at)"
                            + " values (?,'Existing"
                            + " offer','https://example.test','TECH',CURRENT_TIMESTAMP) returning"
                            + " id",
                        Long.class,
                        advertiser);
        long campaign =
                jdbc.queryForObject(
                        "insert into"
                            + " offer_campaigns(name,start_date,end_date,budget,payout_model,payout_value,status,offer_id)"
                            + " values ('Existing"
                            + " campaign',CURRENT_DATE,CURRENT_DATE+30,1000,'CPA_FIXED',50,'ACTIVE',?)"
                            + " returning id",
                        Long.class,
                        offer);
        var originalChecksums =
                jdbc.queryForList(
                        "select version,checksum from flyway_schema_history order by"
                                + " installed_rank");
        // Act
        var flyway =
                Flyway.configure()
                        .dataSource(
                                database.getJdbcUrl(),
                                database.getUsername(),
                                database.getPassword())
                        .load();
        var result = flyway.migrate();
        flyway.validate();
        // Assert
        assertThat(result.migrationsExecuted).isEqualTo(5);
        assertThat(
                        jdbc.queryForList(
                                "select version,checksum from flyway_schema_history where"
                                        + " cast(version as integer)<=8 order by installed_rank"))
                .isEqualTo(originalChecksums);
        assertThat(jdbc.queryForObject("select count(*) from profile_profiles", Integer.class))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "select password_hash from auth_accounts where id=?",
                                String.class,
                                account))
                .isEqualTo("existing-hash");
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from auth_refresh_sessions where account_id=? and"
                                        + " revoked_at is null",
                                Integer.class,
                                account))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "select budget from offer_campaigns where id=?",
                                java.math.BigDecimal.class,
                                campaign))
                .isEqualByComparingTo("1000");
        jdbc.update(
                "insert into affiliate_participations(publisher_id,campaign_id,code,created_at)"
                        + " values (?,?,?,CURRENT_TIMESTAMP)",
                publisher,
                campaign,
                UUID.randomUUID().toString());
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_participations", Integer.class))
                .isEqualTo(1);
    }
}
