package ma.youcode.affiliatlink.offer.repository;

import ma.youcode.affiliatlink.config.TestcontainersConfiguration;
import ma.youcode.affiliatlink.offer.entity.*;
import ma.youcode.affiliatlink.offer.entity.enums.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class CampaignRepositoryIT {
    @Autowired private CampaignRepository campaigns;
    @Autowired private OfferRepository offers;

    @Test
    void shouldSelectCampaignsByOfferAndStatusAndExcludeRequestedId() {
        // Given
        Offer firstOffer = offer(1L);
        Offer otherOffer = offer(2L);
        Campaign active = campaign(firstOffer);
        active.changeStatus(CampaignStatus.ACTIVE);
        Campaign draft = campaign(firstOffer);
        Campaign otherActive = campaign(otherOffer);
        otherActive.changeStatus(CampaignStatus.ACTIVE);
        campaigns.saveAllAndFlush(java.util.List.of(active, draft, otherActive));
        // When / Then
        assertThat(campaigns.findByOfferIdAndStatus(firstOffer.getId(), CampaignStatus.ACTIVE)).containsExactly(active);
        assertThat(campaigns.findByStatus(CampaignStatus.ACTIVE)).containsExactlyInAnyOrder(active, otherActive);
        assertThat(campaigns.findByOfferIdAndStatusExcluding(firstOffer.getId(), CampaignStatus.ACTIVE, draft.getId()))
                .containsExactly(active);
        assertThat(campaigns.findByOfferIdAndStatusExcluding(firstOffer.getId(), CampaignStatus.ACTIVE, active.getId())).isEmpty();
        assertThat(campaigns.findOfferIdById(draft.getId())).contains(firstOffer.getId());
        assertThat(campaigns.findOfferIdById(-1L)).isEmpty();
    }

    @Test
    void shouldEnforceOneActiveCampaignPerOfferInPostgres() {
        Offer offer = offer(1L);
        Campaign first = campaign(offer);
        first.changeStatus(CampaignStatus.ACTIVE);
        campaigns.saveAndFlush(first);
        Campaign second = campaign(offer);
        second.changeStatus(CampaignStatus.ACTIVE);
        assertThatThrownBy(() -> campaigns.saveAndFlush(second)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @CsvSource({"CPC,0", "CPL,-1", "CPA_FIXED,0", "CPA_PERCENT,-0.01", "CPA_PERCENT,100.01"})
    void shouldEnforcePayoutChecksInPostgres(PayoutModel model, BigDecimal value) {
        Campaign campaign = campaign(offer(1L));
        campaign.setPayoutModel(model);
        campaign.setPayoutValue(value);
        assertThatThrownBy(() -> campaigns.saveAndFlush(campaign)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldEnforceStrictDateOrderInPostgres() {
        Campaign campaign = campaign(offer(1L));
        campaign.setEndDate(campaign.getStartDate());
        assertThatThrownBy(() -> campaigns.saveAndFlush(campaign)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private Offer offer(Long advertiser) {
        return offers.saveAndFlush(new Offer(advertiser, "Offer", null, "https://example.com", "TECH"));
    }

    private Campaign campaign(Offer offer) {
        Campaign campaign = new Campaign("Campaign", LocalDate.now(), LocalDate.now().plusDays(5),
                BigDecimal.TEN, PayoutModel.CPC, BigDecimal.ONE, offer.getId());
        campaign.setOffer(offer);
        return campaign;
    }
}
