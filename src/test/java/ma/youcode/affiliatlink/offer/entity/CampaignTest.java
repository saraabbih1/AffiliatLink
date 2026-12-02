package ma.youcode.affiliatlink.offer.entity;

import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.offer.entity.enums.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.*;

class CampaignTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

    @ParameterizedTest(name = "{0} -> {1} allowed={2}")
    @CsvSource({
            "DRAFT,DRAFT,false", "DRAFT,ACTIVE,true", "DRAFT,PAUSED,false", "DRAFT,ENDED,false",
            "ACTIVE,DRAFT,false", "ACTIVE,ACTIVE,false", "ACTIVE,PAUSED,true", "ACTIVE,ENDED,true",
            "PAUSED,DRAFT,false", "PAUSED,ACTIVE,true", "PAUSED,PAUSED,false", "PAUSED,ENDED,true",
            "ENDED,DRAFT,false", "ENDED,ACTIVE,false", "ENDED,PAUSED,false", "ENDED,ENDED,false"
    })
    void shouldEnforceEveryStatusTransition(CampaignStatus from, CampaignStatus to, boolean allowed) {
        // Given
        Campaign campaign = campaign();
        if (from != CampaignStatus.DRAFT) campaign.changeStatus(CampaignStatus.ACTIVE, TODAY);
        if (from == CampaignStatus.PAUSED) campaign.changeStatus(CampaignStatus.PAUSED, TODAY);
        if (from == CampaignStatus.ENDED) campaign.changeStatus(CampaignStatus.ENDED, TODAY);
        // When / Then
        if (allowed) {
            campaign.changeStatus(to, TODAY);
            assertThat(campaign.getStatus()).isEqualTo(to);
        } else {
            assertThatThrownBy(() -> campaign.changeStatus(to, TODAY)).isInstanceOf(InvalidStatusTransitionException.class);
            assertThat(campaign.getStatus()).isEqualTo(from);
        }
    }

    @ParameterizedTest
    @CsvSource({"-1,false", "0,true", "1,true"})
    void shouldCheckExpiryIncludingTodayBoundary(int days, boolean allowed) {
        Campaign campaign = campaign();
        campaign.setEndDate(TODAY.plusDays(days));
        if (allowed) {
            campaign.changeStatus(CampaignStatus.ACTIVE, TODAY);
            assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ACTIVE);
        } else {
            assertThatThrownBy(() -> campaign.changeStatus(CampaignStatus.ACTIVE, TODAY))
                    .isInstanceOf(BusinessRuleException.class).hasMessage("Cannot activate an expired campaign");
            assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
        }
    }

    @Test
    void shouldRejectNullStatusWithoutChangingDraft() {
        Campaign campaign = campaign();
        assertThatThrownBy(() -> campaign.changeStatus(null, TODAY)).isInstanceOf(InvalidRequestException.class);
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
    }

    @Test
    void shouldMaintainBothSidesWhenMovingCampaignToAnotherOffer() {
        Campaign campaign = campaign();
        Offer first = new Offer(1L, "First", null, "https://example.com", "TECH");
        Offer second = new Offer(2L, "Second", null, "https://example.com", "TECH");
        campaign.setOffer(first);
        campaign.setOffer(first);
        assertThat(first.getCampaigns()).containsExactly(campaign);
        campaign.setOffer(second);
        assertThat(first.getCampaigns()).isEmpty();
        assertThat(second.getCampaigns()).containsExactly(campaign);
    }

    private Campaign campaign() {
        return new Campaign("Campaign", TODAY.minusDays(5), TODAY.plusDays(5), BigDecimal.TEN,
                PayoutModel.CPC, BigDecimal.ONE, 1L);
    }
}
