package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.entity.*;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.*;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.offer.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class PostbackRulesTest {

    @Mock ConversionRepository conversions;
    @Mock ClickRepository clicks;
    @Mock CampaignApi campaigns;
    @Mock BudgetService budget;
    @Mock CommissionRepository commissions;
    @Mock ApplicationEventPublisher events;

    private ConversionRegistrationService service() {

        AffiliateProperties properties = new AffiliateProperties(
                Duration.ofDays(30),
                Duration.ofMinutes(10),
                new AffiliateProperties.Postback(60)
        );

        return new ConversionRegistrationService(
                conversions,
                clicks,
                campaigns,
                Mappers.getMapper(ConversionMapper.class),
                CLOCK,
                budget,
                commissions,
                events,
                properties
        );
    }

    @Test
    void idempotenceComesBeforeAgeAndOwnershipChecks() {
        // Arrange
        var conversion = conversion();

        when(conversions.findByAdvertiserIdAndOrderId(15L, "CMD-1001"))
                .thenReturn(Optional.of(conversion));

        var request = new PostbackRequest(
                conversion.getClick().getId(),
                "CMD-1001",
                ConversionType.SALE,
                null
        );

        // Act
        var result = service().register(15L, "CMD-1001", request);

        // Assert
        assertThat(result.created()).isFalse();

        verifyNoInteractions(clicks, campaigns);
    }

    @Test
    void acceptsExactlyThirtyDaysAndRefusesOneSecondOlder() {
        // Arrange
        var boundary = click(
                true, NOW.minus(Duration.ofDays(30)));

        var expired = click(
                true, NOW.minus(Duration.ofDays(30)).minusSeconds(1));

        when(clicks.findById(boundary.getId()))
                .thenReturn(Optional.of(boundary));

        when(clicks.findById(expired.getId()))
                .thenReturn(Optional.of(expired));

        when(campaigns.getConversionPolicy(4L))
                .thenReturn(
                        new CampaignConversionPolicy(4L, 15L, false, true));

        when(conversions.saveAndFlush(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(budget.reserveForConversion(4L, ConversionType.SALE, null))
                .thenReturn(
                        new BudgetReservation(
                                4L,
                                new BigDecimal("50.00"),
                                new BigDecimal("950.00"),
                                false));

        // Act
        var accepted = service().register(
                15L,
                "BOUNDARY",
                new PostbackRequest(
                        boundary.getId(),
                        "BOUNDARY",
                        ConversionType.SALE,
                        null));

        // Assert
        assertThat(accepted.created()).isTrue();

        assertThatThrownBy(
                () -> service().register(
                        15L,
                        "EXPIRED",
                        new PostbackRequest(
                                expired.getId(),
                                "EXPIRED",
                                ConversionType.SALE,
                                null)))
                .isInstanceOf(BusinessRuleException.class);

        verify(conversions, times(1)).saveAndFlush(any());
    }
}