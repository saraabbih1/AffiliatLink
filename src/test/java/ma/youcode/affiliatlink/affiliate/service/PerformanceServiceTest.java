package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.entity.*;
import ma.youcode.affiliatlink.affiliate.mapper.CommissionMapper;
import ma.youcode.affiliatlink.affiliate.repository.*;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.offer.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.data.projection.SpelAwareProxyProjectionFactory;

import java.math.BigDecimal;
import java.util.*;

@ExtendWith(MockitoExtension.class)
class PerformanceServiceTest {
    @Mock CurrentActor user;
    @Mock CampaignApi api;
    @Mock PerformanceRepository repository;
    @Mock CommissionRepository commissions;

    private PerformanceService service() {
        return new PerformanceService(
                user,
                api,
                repository,
                commissions,
                Mappers.getMapper(CommissionMapper.class),
                "https://affiliate.test");
    }

    private <T> T projection(Class<T> type, Map<String, Object> values) {
        return new SpelAwareProxyProjectionFactory().createProjection(type, values);
    }

    private List<ClickStatistics> clicks(Long id) {
        return List.of(
                projection(
                        ClickStatistics.class,
                        Map.of("groupId", id, "totalClicks", 3L, "billableClicks", 2L)));
    }

    private List<ConversionStatistics> conversions(Long id) {
        return List.of(
                projection(ConversionStatistics.class, Map.of("groupId", id, "conversions", 2L)));
    }

    private List<CommissionStatistics> earnings(Long id) {
        return List.of(
                projection(
                        CommissionStatistics.class,
                        Map.of(
                                "groupId",
                                id,
                                "status",
                                CommissionStatus.VALIDEE,
                                "totalAmount",
                                new BigDecimal("50"))),
                projection(
                        CommissionStatistics.class,
                        Map.of(
                                "groupId",
                                id,
                                "status",
                                CommissionStatus.REFUSEE,
                                "totalAmount",
                                new BigDecimal("50"))));
    }

    @Test
    void publisherGetsOnlyOwnParticipationAndSeparateGainStatuses() {
        when(user.requirePublisherProfileId()).thenReturn(7L);
        when(repository.findByPublisherId(eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of(participation())));
        when(repository.clicksByParticipationIds(List.of(1L))).thenReturn(clicks(1L));
        when(repository.conversionsByParticipationIds(List.of(1L))).thenReturn(conversions(1L));
        when(repository.commissionsByParticipationIds(List.of(1L))).thenReturn(earnings(1L));
        var r = service().publisher(0, 10).getContent().get(0);
        assertThat(r.participationId()).isEqualTo(1L);
        assertThat(r.metrics().totalClicks()).isEqualTo(3);
        assertThat(r.metrics().nonBillableClicks()).isEqualTo(1);
        assertThat(r.metrics().conversions()).isEqualTo(2);
        assertThat(r.metrics().validatedEarnings()).isEqualByComparingTo("50");
        assertThat(r.metrics().pendingEarnings()).isZero();
        assertThat(r.metrics().rejectedAmount()).isEqualByComparingTo("50");
        verify(repository, never()).clicksByCampaignIds(any());
    }

    @Test
    void advertiserExcludesRefusedAmountFromCommittedBudget() {
        when(user.requireAdvertiserProfileId()).thenReturn(15L);
        when(api.getAdvertiserCampaigns(eq(15L), any()))
                .thenReturn(
                        new PageImpl<>(
                                List.of(
                                        new CampaignSummary(
                                                4L, "Crème solaire", new BigDecimal("1000")))));
        when(repository.clicksByCampaignIds(List.of(4L))).thenReturn(clicks(4L));
        when(repository.conversionsByCampaignIds(List.of(4L))).thenReturn(conversions(4L));
        when(repository.commissionsByCampaignIds(List.of(4L))).thenReturn(earnings(4L));
        var r = service().advertiser(0, 10).getContent().get(0);
        assertThat(r.committedBudget()).isEqualByComparingTo("50");
        assertThat(r.remainingBudget()).isEqualByComparingTo("950");
    }

    @Test
    void emptyPageDoesNotExecuteEmptyInQueries() {
        when(user.requirePublisherProfileId()).thenReturn(7L);
        when(repository.findByPublisherId(eq(7L), any())).thenReturn(Page.empty());
        assertThat(service().publisher(0, 10)).isEmpty();
        verify(repository, never()).clicksByParticipationIds(any());
    }

    @Test
    void otherAdvertiserCannotReadCampaignMetricsOrHistory() {
        when(user.requireAdvertiserProfileId()).thenReturn(99L);
        when(api.getConversionPolicy(4L))
                .thenReturn(new CampaignConversionPolicy(4L, 15L, false, true));
        assertThatThrownBy(() -> service().campaign(4L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service().campaignCommissions(4L, 0, 10, null))
                .isInstanceOf(ForbiddenOperationException.class);
        verifyNoInteractions(repository, commissions);
    }

    @Test
    void publisherHistoryIsScopedAndPaginated() {
        when(user.requirePublisherProfileId()).thenReturn(7L);
        when(commissions.findPublisherHistory(eq(7L), eq(CommissionStatus.REFUSEE), any()))
                .thenReturn(new PageImpl<>(List.of(commission())));
        assertThat(
                        service()
                                .publisherCommissions(0, 1, CommissionStatus.REFUSEE)
                                .getContent()
                                .get(0)
                                .publisherId())
                .isEqualTo(7L);
        verify(commissions)
                .findPublisherHistory(
                        7L, CommissionStatus.REFUSEE, PageRequest.of(0, 1, Sort.by("id")));
    }

    @Test
    void refusesUnboundedPageSize() {
        when(user.requirePublisherProfileId()).thenReturn(7L);
        assertThatThrownBy(() -> service().publisher(0, 101))
                .isInstanceOf(ma.youcode.affiliatlink.common.InvalidRequestException.class);
        assertThatThrownBy(() -> service().publisher(-1, 10))
                .isInstanceOf(ma.youcode.affiliatlink.common.InvalidRequestException.class);
        verifyNoInteractions(repository);
    }
}
