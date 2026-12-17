package ma.youcode.affiliatlink.offer.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.offer.CampaignStopped;
import ma.youcode.affiliatlink.offer.dto.UpdateCampaignStatusRequest;
import ma.youcode.affiliatlink.offer.entity.Campaign;
import ma.youcode.affiliatlink.offer.entity.Offer;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.offer.entity.enums.PayoutModel;
import ma.youcode.affiliatlink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatlink.offer.repository.*;
import ma.youcode.affiliatlink.profile.ProfileApi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class CampaignBudgetStopTest {
    @Mock CampaignRepository campaigns;
    @Mock OfferRepository offers;
    @Mock CampaignMapper mapper;
    @Mock ProfileApi profiles;
    @Mock ApplicationEventPublisher events;
    @Mock CurrentActor actor;
    @InjectMocks CampaignService service;

    @Test
    void exhaustionPausesUnderLockAndPublishesAnOfferEvent() {
        // Arrange
        var campaign = lockedCampaign();
        // Act
        service.pauseForExhaustedBudget(4L);
        // Assert
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verify(events)
                .publishEvent(
                        argThat(
                                (Object event) ->
                                        event instanceof CampaignStopped stopped
                                                && stopped.campaignId().equals(4L)
                                                && stopped.status().equals("PAUSED")));
        var order = inOrder(offers, campaigns);
        order.verify(offers).findByIdForUpdate(10L);
        order.verify(campaigns).findByIdForBudgetUpdate(4L);
        verifyNoInteractions(actor);
    }

    @Test
    void repeatedExhaustionDoesNotRepeatTheTransition() {
        // Arrange
        var campaign = lockedCampaign();
        campaign.changeStatus(CampaignStatus.PAUSED);
        // Act
        service.pauseForExhaustedBudget(4L);
        // Assert
        verify(campaigns, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }

    @Test
    void foreignOwnerIsRefusedBeforeChangingOrReadingTheCampaignState() {
        // Arrange
        when(campaigns.findOfferIdById(4L)).thenReturn(Optional.of(10L));
        when(offers.findByIdForUpdate(10L))
                .thenReturn(
                        Optional.of(
                                new Offer(15L, "Offer", "Test", "https://example.test", "TECH")));
        doThrow(new ForbiddenOperationException()).when(actor).requireOwnership(15L);
        // Act / Assert
        assertThatThrownBy(
                        () ->
                                service.updateCampaignStatus(
                                        4L, new UpdateCampaignStatusRequest(CampaignStatus.PAUSED)))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(campaigns, never()).findByIdForBudgetUpdate(anyLong());
        verifyNoInteractions(profiles, events);
    }

    private Campaign lockedCampaign() {
        var campaign =
                new Campaign(
                        "Test",
                        LocalDate.now(),
                        LocalDate.now().plusDays(30),
                        new BigDecimal("1000"),
                        PayoutModel.CPC,
                        new BigDecimal("400"),
                        10L);
        ReflectionTestUtils.setField(campaign, "id", 4L);
        campaign.changeStatus(CampaignStatus.ACTIVE);
        when(campaigns.findOfferIdById(4L)).thenReturn(Optional.of(10L));
        when(offers.findByIdForUpdate(10L)).thenReturn(Optional.of(Offer.reference(10L)));
        when(campaigns.findByIdForBudgetUpdate(4L)).thenReturn(Optional.of(campaign));
        return campaign;
    }
}
