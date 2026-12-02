package ma.youcode.affiliatlink.offer;

import ma.youcode.affiliatlink.config.TestcontainersConfiguration;
import ma.youcode.affiliatlink.offer.dto.*;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.offer.service.*;
import ma.youcode.affiliatlink.profile.ProfileSuspended;
import ma.youcode.affiliatlink.profile.dto.AdvertiserCreateRequest;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.profile.services.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

@ApplicationModuleTest(mode = ApplicationModuleTest.BootstrapMode.DIRECT_DEPENDENCIES)
@Import(TestcontainersConfiguration.class)
class OfferModuleIT {
    @Autowired private ProfileService profiles;
    @Autowired private OfferService offers;
    @Autowired private CampaignService campaigns;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void shouldReceiveProfileSuspendedAndPauseOnlyTheMatchingAdvertisersCampaign(Scenario scenario) {
        // Given — real modules and PostgreSQL, committed setup.
        long advertiser = activeAdvertiser();
        long otherAdvertiser = activeAdvertiser();
        long campaign = activeCampaign(advertiser);
        long otherCampaign = activeCampaign(otherAdvertiser);
        // When / Then — Scenario commits the stimulus and awaits the listener's committed state.
        scenario.stimulate(() -> profiles.updateProfileStatus(advertiser, ProfileStatus.SUSPENDED))
                .andWaitAtMost(Duration.ofSeconds(15))
                .andWaitForStateChange(() -> status(campaign), "PAUSED"::equals)
                .andVerifyEvents(events -> {
                    assertThat(events.ofType(ProfileSuspended.class).matching(event -> event.profileId().equals(advertiser)))
                            .hasSize(1);
                    assertThat(events.ofType(AdvertiserCampaignsPaused.class)
                            .matching(event -> event.advertiserId().equals(advertiser)))
                            .hasSize(1);
                    assertThat(status(otherCampaign)).isEqualTo("ACTIVE");
                });
    }

    private long activeAdvertiser() {
        long id = profiles.createAdvertiser(new AdvertiserCreateRequest(UUID.randomUUID() + "@test.com",
                "Company", "Tech", "https://example.com")).id();
        profiles.updateProfileStatus(id, ProfileStatus.ACTIVE);
        return id;
    }

    private long activeCampaign(long advertiser) {
        long offer = offers.create(new CreateOfferRequest(advertiser, "Offer", null,
                "https://example.com", "TECH", Set.of())).id();
        long campaign = campaigns.createCampaign(offer, new CreateCampaignRequest("Campaign", LocalDate.now(),
                LocalDate.now().plusDays(5), BigDecimal.TEN, "CPC", BigDecimal.ONE)).id();
        campaigns.updateCampaignStatus(campaign, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE));
        return campaign;
    }

    private String status(long campaign) {
        return jdbc.queryForObject("select status from offer_campaigns where id=?", String.class, campaign);
    }
}
