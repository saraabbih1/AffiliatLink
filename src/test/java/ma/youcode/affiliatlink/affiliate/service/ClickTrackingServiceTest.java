package ma.youcode.affiliatlink.affiliate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.entity.Click;
import ma.youcode.affiliatlink.affiliate.entity.Participation;
import ma.youcode.affiliatlink.affiliate.repository.ClickRepository;
import ma.youcode.affiliatlink.affiliate.repository.ParticipationRepository;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.affiliate.security.IpHasher;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignTrackingTarget;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@ExtendWith(MockitoExtension.class)
class ClickTrackingServiceTest {

    @Mock ParticipationRepository participations;
    @Mock ClickRepository clicks;
    @Mock CampaignApi campaigns;
    @Mock IpHasher hasher;
    @Mock BudgetService budget;
    @Mock CommissionRepository commissions;
    @Mock ApplicationEventPublisher events;

    final Instant now = Instant.parse("2026-12-17T10:00:00Z");

    private TrackingService service() {
        return new TrackingService(
                participations,
                clicks,
                campaigns,
                hasher,
                Clock.fixed(now, ZoneOffset.UTC),
                budget,
                commissions,
                events,
                new AffiliateProperties(
                        Duration.ofDays(30),
                        Duration.ofMinutes(10),
                        new AffiliateProperties.Postback(60)
                )
        );
    }

    @Test
    void unknownLinkNeverHashesOrRecordsAnIp() {
        // Arrange: no participation for this code.
        // Act / Assert
        assertThatThrownBy(
                () -> service().track("unknown", "192.0.2.1"))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(hasher, clicks);
    }

    @Test
    void repeatedClickStillRedirectsAndUsesTheExactTenMinuteCutoff() {
        // Arrange
        var participation = new Participation(7L, 4L);

        ReflectionTestUtils.setField(participation, "id", 1L);

        when(participations.findCampaignIdByCode("code"))
                .thenReturn(Optional.of(4L));

        when(participations.findByCodeForTracking("code"))
                .thenReturn(Optional.of(participation));

        when(campaigns.getTrackingTarget(4L))
                .thenReturn(
                        new CampaignTrackingTarget(
                                4L, "https://example.test/?aff_click_id=old", true));

        when(hasher.hash("192.0.2.1"))
                .thenReturn("a".repeat(64));

        when(clicks.existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                1L, "a".repeat(64), now.minusSeconds(600)))
                .thenReturn(true);

        when(clicks.saveAndFlush(any()))
                .thenAnswer(invocation -> {
                    Click click = invocation.getArgument(0);
                    ReflectionTestUtils.setField(click, "id", UUID.randomUUID());
                    return click;
                });

        // Act
        var destination = service().track("code", "192.0.2.1");

        // Assert
        assertThat(destination.toString())
                .contains("aff_click_id=")
                .doesNotContain("aff_click_id=old");

        verify(clicks).saveAndFlush(argThat(click -> !click.isBillable()));

        verify(clicks)
                .existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                        1L, "a".repeat(64), now.minusSeconds(600));
    }
}