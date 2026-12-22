package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.entity.*;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.*;
import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.offer.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;

@ExtendWith(MockitoExtension.class)
class ConversionRegistrationServiceTest {

    @Mock ConversionRepository conversions;
    @Mock ClickRepository clicks;
    @Mock CampaignApi api;
    @Mock BudgetService budget;
    @Mock CommissionRepository commissions;
    @Mock ApplicationEventPublisher events;

    private ConversionRegistrationService service() {
        return service(Duration.ofDays(30));
    }

    private ConversionRegistrationService service(Duration attributionWindow) {

        AffiliateProperties properties = new AffiliateProperties(
                attributionWindow,
                Duration.ofMinutes(10),
                new AffiliateProperties.Postback(60)
        );

        return new ConversionRegistrationService(
                conversions,
                clicks,
                api,
                Mappers.getMapper(ConversionMapper.class),
                CLOCK,
                budget,
                commissions,
                events,
                properties
        );
    }

    private PostbackRequest request(Click c) {
        return new PostbackRequest(
                c.getId(), "CMD-1001", ConversionType.SALE, null);
    }

    private void owned(Click c) {
        when(clicks.findById(c.getId()))
                .thenReturn(Optional.of(c));

        when(api.getConversionPolicy(4L))
                .thenReturn(
                        new CampaignConversionPolicy(4L, 15L, false, true));
    }

    private void save() {
        when(budget.reserveForConversion(4L, ConversionType.SALE, null))
                .thenReturn(
                        new BudgetReservation(
                                4L, new BigDecimal("50"), BigDecimal.ZERO, true));

        when(conversions.saveAndFlush(any()))
                .thenAnswer(i -> {
                    Conversion c = i.getArgument(0);
                    ReflectionTestUtils.setField(c, "id", 1L);
                    return c;
                });
    }

    @Test
    void checksIdempotenceBeforeAgeOwnershipAndBudget() {
        Conversion old = conversion();

        when(conversions.findByAdvertiserIdAndOrderId(15L, "CMD-1001"))
                .thenReturn(Optional.of(old));

        var r = service().register(
                15L, "CMD-1001", request(old.getClick()));

        assertThat(r.created()).isFalse();
        assertThat(r.response().id()).isEqualTo(1L);

        verifyNoInteractions(clicks, api, budget, commissions, events);
    }

    @Test
    void rejectsUnknownClick() {
        Click c = click(true);

        assertThatThrownBy(
                () -> service().register(15L, "CMD-1001", request(c)))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(budget, commissions);
    }

    @Test
    void rejectsOtherAdvertisersClick() {
        Click c = click(true);

        when(clicks.findById(c.getId()))
                .thenReturn(Optional.of(c));

        when(api.getConversionPolicy(4L))
                .thenReturn(
                        new CampaignConversionPolicy(4L, 99L, false, true));

        assertThatThrownBy(
                () -> service().register(15L, "CMD-1001", request(c)))
                .isInstanceOf(ForbiddenOperationException.class);

        verifyNoInteractions(budget, commissions);
    }

    @Test
    void rejectsClickOlderThanThirtyDays() {
        Click c = click(
                true, NOW.minus(Duration.ofDays(30)).minusSeconds(1));

        owned(c);

        assertThatThrownBy(
                () -> service().register(15L, "CMD-1001", request(c)))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(budget, commissions);
    }

    @Test
    void acceptsClickAtExactlyThirtyDays() {
        Click c = click(true, NOW.minus(Duration.ofDays(30)));

        owned(c);
        save();

        assertThat(
                service().register(15L, "CMD-1001", request(c)).created())
                .isTrue();
    }

    @Test
    void rejectsIncompatibleConversionType() {
        Click c = click(true);

        owned(c);

        PostbackRequest r = new PostbackRequest(
                c.getId(), "CMD-1001", ConversionType.SIGNUP, null);

        assertThatThrownBy(
                () -> service().register(15L, "CMD-1001", r))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(budget, commissions);
    }

    @Test
    void budgetFailureSavesNeitherConversionNorCommission() {
        Click c = click(true);

        owned(c);

        when(budget.reserveForConversion(4L, ConversionType.SALE, null))
                .thenThrow(new BusinessRuleException("budget"));

        assertThatThrownBy(
                () -> service().register(15L, "CMD-1001", request(c)))
                .isInstanceOf(BusinessRuleException.class);

        verify(conversions, never()).saveAndFlush(any());
        verifyNoInteractions(commissions, events);
    }

    @Test
    void registersConversionAndCommissionBeforePublishingExhaustion() {
        Click c = click(true);

        owned(c);
        save();

        var r = service().register(15L, "CMD-1001", request(c));

        assertThat(r.created()).isTrue();
        assertThat(r.response().clickId()).isEqualTo(c.getId());

        var order = inOrder(budget, conversions, commissions, events);

        order.verify(budget)
                .reserveForConversion(4L, ConversionType.SALE, null);

        order.verify(conversions).saveAndFlush(any());

        order.verify(commissions)
                .saveAndFlush(
                        argThat(cm ->
                                cm.getStatus() == CommissionStatus.EN_ATTENTE
                                        && cm.getConversion() != null));

        order.verify(events).publishEvent(isA(BudgetEpuise.class));
    }

    @Test
    void usesConfiguredAttributionWindow() {
        Duration customWindow = Duration.ofDays(7);

        Click c = click(true, NOW.minus(Duration.ofDays(10)));

        owned(c);

        assertThatThrownBy(
                () -> service(customWindow)
                        .register(15L, "CMD-1001", request(c)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("The click attribution window has expired");

        verifyNoInteractions(budget, commissions, events);

        verify(conversions, never()).saveAndFlush(any());
    }
}