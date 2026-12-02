package ma.youcode.affiliatlink.offer.service;

import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.offer.AdvertiserCampaignsPaused;
import ma.youcode.affiliatlink.offer.dto.*;
import ma.youcode.affiliatlink.offer.entity.*;
import ma.youcode.affiliatlink.offer.entity.enums.*;
import ma.youcode.affiliatlink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatlink.offer.repository.*;
import ma.youcode.affiliatlink.profile.ProfileApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {
    @Mock private CampaignRepository campaignRepository;
    @Mock private OfferRepository offerRepository;
    @Mock private CampaignMapper campaignMapper;
    @Mock private ProfileApi profileApi;
    @Mock private ApplicationEventPublisher eventPublisher;
    @InjectMocks private CampaignService campaignService;

    @Test
    void shouldPauseAllActiveCampaignsForAdvertiser() {
        // Given
        Campaign first = campaign();
        Campaign second = campaign();
        first.changeStatus(CampaignStatus.ACTIVE);
        second.changeStatus(CampaignStatus.ACTIVE);
        when(offerRepository.findOfferIdsByAdvertiserId(1L)).thenReturn(List.of(10L));
        lockOffer();
        when(campaignRepository.findByOfferIdAndStatus(10L, CampaignStatus.ACTIVE)).thenReturn(List.of(first, second));
        org.springframework.test.util.ReflectionTestUtils.setField(first, "id", 1L);
        org.springframework.test.util.ReflectionTestUtils.setField(second, "id", 2L);
        // When
        campaignService.pauseActiveCampaignsForAdvertiser(1L);
        // Then
        assertThat(first.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        assertThat(second.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verify(campaignRepository).saveAll(List.of(first, second));
        verify(eventPublisher).publishEvent(new AdvertiserCampaignsPaused(1L, List.of(1L, 2L)));
    }

    @Test
    void shouldNotPublishPauseEventWhenAdvertiserHasNoActiveCampaigns() {
        when(offerRepository.findOfferIdsByAdvertiserId(1L)).thenReturn(List.of(10L));
        lockOffer();
        when(campaignRepository.findByOfferIdAndStatus(10L, CampaignStatus.ACTIVE)).thenReturn(List.of());
        campaignService.pauseActiveCampaignsForAdvertiser(1L);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldRejectInvalidTransitionFromDraftToEnded() {
        // Given
        Campaign campaign = campaign();
        findCampaign(campaign);
        // When / Then
        assertThatThrownBy(() -> campaignService.updateCampaignStatus(1L,
                new UpdateCampaignStatusRequest(CampaignStatus.ENDED)))
                .isInstanceOf(InvalidStatusTransitionException.class).hasMessageContaining("DRAFT to ENDED");
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
        verify(campaignRepository, never()).saveAndFlush(any());
        verify(campaignRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void shouldRejectActivationOfExpiredCampaign() {
        Campaign campaign = campaign();
        campaign.setEndDate(LocalDate.now().minusDays(1));
        findCampaign(campaign);
        assertThatThrownBy(() -> campaignService.updateCampaignStatus(1L,
                new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE)))
                .isInstanceOf(BusinessRuleException.class).hasMessage("Cannot activate an expired campaign");
        verify(campaignRepository, never()).saveAndFlush(any());
        verify(campaignRepository, never()).saveAllAndFlush(any());
    }

    @Test
    void shouldFlushPreviousCampaignPauseBeforeActivatingTheNextCampaign() {
        // Given
        Campaign previous = campaign();
        previous.changeStatus(CampaignStatus.ACTIVE);
        Campaign next = campaign();
        findCampaign(next);
        when(campaignRepository.findByOfferIdAndStatusExcluding(10L, CampaignStatus.ACTIVE, 1L))
                .thenReturn(List.of(previous));
        when(campaignRepository.saveAndFlush(next)).thenReturn(next);
        CampaignResponse response = response(next, CampaignStatus.ACTIVE);
        when(campaignMapper.toResponse(next)).thenReturn(response);
        // When
        assertThat(campaignService.updateCampaignStatus(1L, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE)))
                .isSameAs(response);
        // Then
        assertThat(previous.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        assertThat(next.getStatus()).isEqualTo(CampaignStatus.ACTIVE);
        InOrder order = inOrder(profileApi, campaignRepository);
        order.verify(profileApi).requireActiveAdvertiser(1L);
        order.verify(campaignRepository).saveAllAndFlush(List.of(previous));
        order.verify(campaignRepository).saveAndFlush(next);
    }

    @Test
    void shouldPauseCampaignWithoutRequiringAnActiveAdvertiser() {
        Campaign campaign = campaign();
        campaign.changeStatus(CampaignStatus.ACTIVE);
        findCampaign(campaign);
        when(campaignRepository.saveAndFlush(campaign)).thenReturn(campaign);
        campaignService.updateCampaignStatus(1L, new UpdateCampaignStatusRequest(CampaignStatus.PAUSED));
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verifyNoInteractions(profileApi);
    }

    @ParameterizedTest
    @CsvSource({"CPC,0.01", "CPL,0.01", "CPA_FIXED,0.01", "CPA_PERCENT,0", "CPA_PERCENT,100", "CPA_PERCENT,50"})
    void shouldCreateDraftCampaignForValidPayoutBoundaries(String model, BigDecimal value) {
        // Given
        lockOffer();
        CreateCampaignRequest request = request(model, value);
        Campaign campaign = campaign();
        when(campaignMapper.toPayoutModel(model)).thenReturn(PayoutModel.valueOf(model));
        when(campaignMapper.toEntity(request, 10L)).thenReturn(campaign);
        when(campaignRepository.saveAndFlush(campaign)).thenReturn(campaign);
        CampaignResponse response = response(campaign, CampaignStatus.DRAFT);
        when(campaignMapper.toResponse(campaign)).thenReturn(response);
        // When / Then
        assertThat(campaignService.createCampaign(10L, request)).isSameAs(response);
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
        assertThat(campaign.getOffer().getAdvertiserId()).isEqualTo(1L);
        verify(profileApi).requireActiveAdvertiser(1L);
        verify(campaignRepository).saveAndFlush(campaign);
    }

    @ParameterizedTest
    @CsvSource({"CPC,0", "CPC,-0.01", "CPL,0", "CPL,-1", "CPA_FIXED,0", "CPA_FIXED,-1",
            "CPA_PERCENT,-0.01", "CPA_PERCENT,100.01"})
    void shouldRejectInvalidPayoutBoundariesWithoutSaving(String model, BigDecimal value) {
        lockOffer();
        when(campaignMapper.toPayoutModel(model)).thenReturn(PayoutModel.valueOf(model));
        assertThatThrownBy(() -> campaignService.createCampaign(10L, request(model, value)))
                .isInstanceOf(InvalidRequestException.class).extracting("field").isEqualTo("payoutValue");
        verify(campaignRepository, never()).saveAndFlush(any());
        verify(campaignMapper, never()).toEntity(any(), any());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {-1, 0})
    void shouldRejectEndDateNotStrictlyAfterStartDate(int offset) {
        lockOffer();
        LocalDate start = LocalDate.now();
        CreateCampaignRequest request = new CreateCampaignRequest("Campaign", start, start.plusDays(offset),
                BigDecimal.TEN, "CPC", BigDecimal.ONE);
        assertThatThrownBy(() -> campaignService.createCampaign(10L, request))
                .isInstanceOf(InvalidRequestException.class).hasMessage("End date must be after start date");
        verifyNoInteractions(campaignRepository);
    }

    @ParameterizedTest
    @CsvSource({"0", "-0.01"})
    void shouldRejectNonPositiveBudget(BigDecimal budget) {
        lockOffer();
        CreateCampaignRequest request = new CreateCampaignRequest("Campaign", LocalDate.now(), LocalDate.now().plusDays(1),
                budget, "CPC", BigDecimal.ONE);
        assertThatThrownBy(() -> campaignService.createCampaign(10L, request))
                .isInstanceOf(InvalidRequestException.class).extracting("field").isEqualTo("budget");
        verifyNoInteractions(campaignRepository);
    }

    @Test
    void shouldRejectMissingOffer() {
        when(offerRepository.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> campaignService.createCampaign(10L, request("CPC", BigDecimal.ONE)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Offer not found");
        verifyNoInteractions(profileApi, campaignRepository);
    }

    @Test
    void shouldRejectMissingCampaign() {
        when(campaignRepository.findOfferIdById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> campaignService.updateCampaignStatus(1L, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Campaign not found");
        verifyNoInteractions(offerRepository, profileApi);
    }

    @Test
    void shouldRejectMissingStatus() {
        assertThatThrownBy(() -> campaignService.updateCampaignStatus(1L, new UpdateCampaignStatusRequest(null)))
                .isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(campaignRepository, offerRepository);
    }

    @Test
    void shouldReturnCampaignsWithRequestedStatus() {
        Campaign campaign = campaign();
        when(campaignRepository.findByStatus(CampaignStatus.DRAFT)).thenReturn(List.of(campaign));
        CampaignResponse response = response(campaign, CampaignStatus.DRAFT);
        when(campaignMapper.toResponse(campaign)).thenReturn(response);
        assertThat(campaignService.getCampaignsByStatus(CampaignStatus.DRAFT)).containsExactly(response);
        assertThatThrownBy(() -> campaignService.getCampaignsByStatus(null)).isInstanceOf(InvalidRequestException.class);
    }

    private void lockOffer() {
        when(offerRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(
                new Offer(1L, "Offer", null, "https://example.com", "TECH")));
    }

    private void findCampaign(Campaign campaign) {
        when(campaignRepository.findOfferIdById(1L)).thenReturn(Optional.of(10L));
        lockOffer();
        when(campaignRepository.findById(1L)).thenReturn(Optional.of(campaign));
    }

    private Campaign campaign() {
        return new Campaign("Campaign", LocalDate.now().minusDays(1), LocalDate.now().plusDays(10),
                BigDecimal.TEN, PayoutModel.CPC, BigDecimal.ONE, 10L);
    }

    private CreateCampaignRequest request(String model, BigDecimal value) {
        return new CreateCampaignRequest("Campaign", LocalDate.now(), LocalDate.now().plusDays(10),
                BigDecimal.TEN, model, value);
    }

    private CampaignResponse response(Campaign campaign, CampaignStatus status) {
        return new CampaignResponse(1L, campaign.getName(), campaign.getStartDate(), campaign.getEndDate(),
                campaign.getBudget(), campaign.getPayoutModel(), campaign.getPayoutValue(), status, 10L);
    }
}
