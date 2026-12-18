package ma.youcode.affiliatlink.offer.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock private CampaignRepository campaignRepository;

    @Mock private OfferRepository offerRepository;

    @Mock private CampaignMapper campaignMapper;

    @Mock private ProfileApi profileApi;

    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private CampaignService campaignService;

    @Mock private ma.youcode.affiliatlink.common.CurrentActor currentActor;

    @Test
    void shouldRejectForeignOfferBeforeValidationMappingOrPersistence() {
        var offer = new Offer(42L, "Offer", "Test", "https://example.test/offer", "TECH");
        when(offerRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(offer));
        org.mockito.Mockito.doThrow(
                        new ma.youcode.affiliatlink.common.ForbiddenOperationException())
                .when(currentActor)
                .requireOwnership(42L);
        assertThatThrownBy(() -> campaignService.createCampaign(10L, null))
                .isInstanceOf(ma.youcode.affiliatlink.common.ForbiddenOperationException.class);
        org.mockito.Mockito.verifyNoInteractions(
                profileApi, campaignMapper, campaignRepository, eventPublisher);
    }

    @Test
    void shouldCreateCampaignAfterConfirmingOfferOwnership() {
        var offer = new Offer(42L, "Offer", "Test", "https://example.test/offer", "TECH");
        var request =
                new ma.youcode.affiliatlink.offer.dto.CreateCampaignRequest(
                        "Campaign",
                        LocalDate.now(),
                        LocalDate.now().plusDays(7),
                        BigDecimal.TEN,
                        "CPC",
                        BigDecimal.ONE);
        var campaign = mock(Campaign.class);
        var response = mock(ma.youcode.affiliatlink.offer.dto.CampaignResponse.class);
        when(offerRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(offer));
        when(campaignMapper.toPayoutModel("CPC")).thenReturn(PayoutModel.CPC);
        when(campaignMapper.toEntity(request, 10L)).thenReturn(campaign);
        when(campaignRepository.saveAndFlush(campaign)).thenReturn(campaign);
        when(campaignMapper.toResponse(campaign)).thenReturn(response);
        org.assertj.core.api.Assertions.assertThat(campaignService.createCampaign(10L, request))
                .isSameAs(response);
        var order =
                org.mockito.Mockito.inOrder(
                        currentActor, profileApi, campaignMapper, campaignRepository);
        order.verify(currentActor).requireOwnership(42L);
        order.verify(profileApi).requireActiveAdvertiser(42L);
        order.verify(campaignMapper).toPayoutModel("CPC");
        order.verify(campaignMapper).toEntity(request, 10L);
        order.verify(campaignRepository).saveAndFlush(campaign);
    }

    @Test
    void shouldPauseAllActiveCampaignsForAdvertiser() {
        Long advertiserId = 1L;
        Long offerId = 10L;
        Offer offer = Offer.reference(offerId);

        Campaign campaign1 = mock(Campaign.class);
        Campaign campaign2 = mock(Campaign.class);
        when(campaign1.getId()).thenReturn(100L);
        when(campaign2.getId()).thenReturn(101L);
        when(campaign1.getStatus()).thenReturn(CampaignStatus.PAUSED);
        when(campaign2.getStatus()).thenReturn(CampaignStatus.PAUSED);

        List<Campaign> campaigns = List.of(campaign1, campaign2);

        when(offerRepository.findOfferIdsByAdvertiserId(advertiserId)).thenReturn(List.of(offerId));
        when(offerRepository.findByIdForUpdate(offerId)).thenReturn(Optional.of(offer));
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
        Campaign campaign =
                new Campaign(
                        "Test campaign",
                        today,
                        today.plusDays(7),
                        BigDecimal.TEN,
                        PayoutModel.CPC,
                        BigDecimal.ONE,
                        offerId);

        when(campaignRepository.findOfferIdById(campaignId)).thenReturn(Optional.of(offerId));
        when(offerRepository.findByIdForUpdate(offerId)).thenReturn(Optional.of(offer));
        when(campaignRepository.findByIdForBudgetUpdate(campaignId))
                .thenReturn(Optional.of(campaign));

        assertThatThrownBy(
                        () ->
                                campaignService.updateCampaignStatus(
                                        campaignId,
                                        new UpdateCampaignStatusRequest(CampaignStatus.ENDED)))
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

        Offer offer =
                new Offer(advertiserId, "Test offer", "Description", "https://example.com", "TECH");
        Campaign campaign =
                new Campaign(
                        "Expired campaign",
                        today.minusDays(7),
                        today.minusDays(1),
                        BigDecimal.TEN,
                        PayoutModel.CPC,
                        BigDecimal.ONE,
                        offerId);

        when(campaignRepository.findOfferIdById(campaignId)).thenReturn(Optional.of(offerId));
        when(offerRepository.findByIdForUpdate(offerId)).thenReturn(Optional.of(offer));
        when(campaignRepository.findByIdForBudgetUpdate(campaignId))
                .thenReturn(Optional.of(campaign));

        assertThatThrownBy(
                        () ->
                                campaignService.updateCampaignStatus(
                                        campaignId,
                                        new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Cannot activate an expired campaign");

        verify(profileApi).requireActiveAdvertiser(advertiserId);
        verify(campaignRepository, never()).saveAndFlush(any(Campaign.class));
    }
}
