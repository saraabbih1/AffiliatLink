package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.entity.*;
import ma.youcode.affiliatlink.affiliate.repository.*;
import ma.youcode.affiliatlink.affiliate.security.IpHasher;
import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.offer.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;

@ExtendWith(MockitoExtension.class)
class TrackingServiceTest {

    @Mock ParticipationRepository parts;
    @Mock ClickRepository clicks;
    @Mock CampaignApi api;
    @Mock IpHasher hasher;
    @Mock BudgetService budget;
    @Mock CommissionRepository commissions;
    @Mock ApplicationEventPublisher events;

    private TrackingService service() {
        return service(Duration.ofMinutes(10));
    }

    private TrackingService service(Duration dedupWindow) {

        AffiliateProperties properties = new AffiliateProperties(
                Duration.ofDays(30),
                dedupWindow,
                new AffiliateProperties.Postback(60)
        );

        return new TrackingService(
                parts,
                clicks,
                api,
                hasher,
                CLOCK,
                budget,
                commissions,
                events,
                properties
        );
    }

    private void link() {
        when(parts.findCampaignIdByCode("code"))
                .thenReturn(Optional.of(4L));

        when(parts.findByCodeForTracking("code"))
                .thenReturn(Optional.of(participation()));

        when(api.getTrackingTarget(4L))
                .thenReturn(
                        new CampaignTrackingTarget(
                                4L,
                                "https://example.test/offer?x=1&aff_click_id=old",
                                true));

        when(hasher.hash("192.0.2.1")).thenReturn(HASH);

        when(clicks.saveAndFlush(any()))
                .thenAnswer(i -> {
                    Click c = i.getArgument(0);
                    ReflectionTestUtils.setField(c, "id", UUID.randomUUID());
                    return c;
                });
    }

    @Test
    void unknownCodeDoesNotRecordAnything() {
        assertThatThrownBy(
                () -> service().track("unknown", "192.0.2.1"))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(clicks, commissions, budget);
    }

    @Test
    void stopsBeforeRecordingClickWhenCampaignIsPaused() {
        when(parts.findCampaignIdByCode("code"))
                .thenReturn(Optional.of(4L));

        when(api.getActivePayoutTermsForUpdate(4L))
                .thenThrow(new BusinessRuleException("paused"));

        assertThatThrownBy(
                () -> service().track("code", "192.0.2.1"))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(clicks, budget, commissions);
    }

    @Test
    void givesFreshClickIdAndCreatesNoCpcCommissionForCpa() {
        link();

        when(budget.reserveForClick(4L))
                .thenReturn(Optional.empty());

        var uri = service().track("code", "192.0.2.1");

        assertThat(uri.toString())
                .startsWith("https://example.test/offer?x=1&aff_click_id=")
                .doesNotContain("aff_click_id=old");

        verifyNoInteractions(commissions, events);

        var order = inOrder(api, parts, clicks);

        order.verify(api).getActivePayoutTermsForUpdate(4L);
        order.verify(parts).findByCodeForTracking("code");

        order.verify(clicks)
                .existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                        1L, HASH, NOW.minusSeconds(600));

        order.verify(clicks).saveAndFlush(any());
    }

    @Test
    void repeatedClickStillRedirectsWithoutCommission() {
        link();

        when(clicks.existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                anyLong(), anyString(), any()))
                .thenReturn(true);

        service().track("code", "192.0.2.1");

        verify(clicks).saveAndFlush(argThat(c -> !c.isBillable()));

        verifyNoInteractions(budget, commissions, events);
    }

    @Test
    void billableCpcCreatesPendingCommissionAndBudgetEvent() {
        link();

        when(budget.reserveForClick(4L))
                .thenReturn(
                        Optional.of(
                                new BudgetReservation(
                                        4L,
                                        new BigDecimal("400"),
                                        new BigDecimal("200"),
                                        true)));

        service().track("code", "192.0.2.1");

        verify(commissions)
                .saveAndFlush(
                        argThat(c ->
                                c.getStatus() == CommissionStatus.EN_ATTENTE
                                        && c.getConversion() == null
                                        && c.getAmount()
                                        .compareTo(new BigDecimal("400")) == 0));

        verify(events).publishEvent(isA(BudgetEpuise.class));
    }

    @Test
    void unfundedCpcFailsWith404() {
        link();

        when(budget.reserveForClick(4L))
                .thenThrow(new BusinessRuleException("insufficient"));

        assertThatThrownBy(
                () -> service().track("code", "192.0.2.1"))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(commissions, events);
    }

    @Test
    void refusesInvalidDestinationBeforeSavingClick() {
        when(parts.findCampaignIdByCode("code"))
                .thenReturn(Optional.of(4L));

        when(parts.findByCodeForTracking("code"))
                .thenReturn(Optional.of(participation()));

        when(api.getTrackingTarget(4L))
                .thenReturn(
                        new CampaignTrackingTarget(
                                4L, "javascript:alert(1)", true));

        assertThatThrownBy(
                () -> service().track("code", "192.0.2.1"))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(clicks, hasher);
    }

    @Test
    void usesConfiguredDedupWindow() {
        // Arrange
        link();

        Duration customWindow = Duration.ofMinutes(20);

        when(clicks.existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                1L, HASH, NOW.minus(customWindow)))
                .thenReturn(true);

        // Act
        service(customWindow).track("code", "192.0.2.1");

        // Assert
        verify(clicks)
                .existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                        1L, HASH, NOW.minus(customWindow));

        verify(clicks).saveAndFlush(argThat(c -> !c.isBillable()));

        verifyNoInteractions(budget, commissions, events);
    }
}