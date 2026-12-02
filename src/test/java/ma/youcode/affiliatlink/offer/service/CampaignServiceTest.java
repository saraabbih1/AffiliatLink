package ma.youcode.affiliatlink.offer.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.InvalidStatusTransitionException;
import ma.youcode.affiliatlink.offer.AdvertiserCampaignsPaused;
import ma.youcode.affiliatlink.offer.dto.UpdateCampaignStatusRequest;
import ma.youcode.affiliatlink.offer.entity.Campaign;
import ma.youcode.affiliatlink.offer.entity.Offer;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.offer.entity.enums.PayoutModel;
import ma.youcode.affiliatlink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatlink.offer.repository.CampaignRepository;
import ma.youcode.affiliatlink.offer.repository.OfferRepository;
import ma.youcode.affiliatlink.profile.ProfileApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock
    private CampaignRepository campaignRepository;

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private CampaignMapper campaignMapper;

    @Mock
    private ProfileApi profileApi;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private CampaignService campaignService;

    @Test
    void shouldPauseAllActiveCampaignsForAdvertiser() {
        Long advertiserId = 1L;
        Long offerId = 10L;
        Offer offer = Offer.reference(offerId);

        Campaign campaign1 = mock(Campaign.class);
        Campaign campaign2 = mock(Campaign.class);
        when(campaign1.getId()).thenReturn(100L);
        when(campaign2.getId()).thenReturn(101L);

        List<Campaign> campaigns = List.of(campaign1, campaign2);

        when(offerRepository.findOfferIdsByAdvertiserId(advertiserId))
                .thenReturn(List.of(offerId));
        when(offerRepository.findByIdForUpdate(offerId))
                .thenReturn(Optional.of(offer));
        when(campaignRepository.findByOfferIdAndStatus(offerId, CampaignStatus.ACTIVE))
                .thenReturn(campaigns);

        campaignService.pauseActiveCampaignsForAdvertiser(advertiserId);

        verify(campaign1).changeStatus(CampaignStatus.PAUSED);
        verify(campaign2).changeStatus(CampaignStatus.PAUSED);
        verify(campaignRepository).saveAll(campaigns);
        verify(eventPublisher).publishEvent(any(AdvertiserCampaignsPaused.class));
    }

    @Test
    void shouldRejectInvalidTransitionFromDraftToEnded() {
        Long campaignId = 1L;
        Long offerId = 10L;
        LocalDate today = LocalDate.now();

        Offer offer = Offer.reference(offerId);
        Campaign campaign = new Campaign(
                "Test campaign",
                today,
                today.plusDays(7),
                BigDecimal.TEN,
                PayoutModel.CPC,
                BigDecimal.ONE,
                offerId
        );

        when(campaignRepository.findOfferIdById(campaignId))
                .thenReturn(Optional.of(offerId));
        when(offerRepository.findByIdForUpdate(offerId))
                .thenReturn(Optional.of(offer));
        when(campaignRepository.findById(campaignId))
                .thenReturn(Optional.of(campaign));

        assertThatThrownBy(() -> campaignService.updateCampaignStatus(
                campaignId, new UpdateCampaignStatusRequest(CampaignStatus.ENDED)))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("Invalid campaign status transition");

        verify(campaignRepository, never()).saveAndFlush(any(Campaign.class));
    }

    @Test
    void shouldRejectActivationOfExpiredCampaign() {
        Long campaignId = 1L;
        Long offerId = 10L;
        Long advertiserId = 5L;
        LocalDate today = LocalDate.now();

        Offer offer = new Offer(
                advertiserId,
                "Test offer",
                "Description",
                "https://example.com",
                "TECH"
        );
        Campaign campaign = new Campaign(
                "Expired campaign",
                today.minusDays(7),
                today.minusDays(1),
                BigDecimal.TEN,
                PayoutModel.CPC,
                BigDecimal.ONE,
                offerId
        );

        when(campaignRepository.findOfferIdById(campaignId))
                .thenReturn(Optional.of(offerId));
        when(offerRepository.findByIdForUpdate(offerId))
                .thenReturn(Optional.of(offer));
        when(campaignRepository.findById(campaignId))
                .thenReturn(Optional.of(campaign));

        assertThatThrownBy(() -> campaignService.updateCampaignStatus(
                campaignId, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Cannot activate an expired campaign");

        verify(profileApi).requireActiveAdvertiser(advertiserId);
        verify(campaignRepository, never()).saveAndFlush(any(Campaign.class));
    }
}