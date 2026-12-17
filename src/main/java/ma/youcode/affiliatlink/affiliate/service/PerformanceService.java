package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.dto.AdvertiserPerformanceResponse;
import ma.youcode.affiliatlink.affiliate.dto.CommissionResponse;
import ma.youcode.affiliatlink.affiliate.dto.PerformanceMetrics;
import ma.youcode.affiliatlink.affiliate.dto.PublisherPerformanceResponse;
import ma.youcode.affiliatlink.affiliate.entity.CommissionStatus;
import ma.youcode.affiliatlink.affiliate.mapper.CommissionMapper;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.affiliate.repository.PerformanceRepository;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.common.InvalidRequestException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignSummary;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class PerformanceService {

    private final CurrentActor currentUser;
    private final CampaignApi campaignApi;
    private final PerformanceRepository repository;
    private final CommissionRepository commissions;
    private final CommissionMapper mapper;
    private final String publicBaseUrl;

    public PerformanceService(
            CurrentActor currentUser,
            CampaignApi campaignApi,
            PerformanceRepository repository,
            CommissionRepository commissions,
            CommissionMapper mapper,
            @Value("${affiliatlink.affiliate.public-base-url:http://localhost:8081}")
                    String publicBaseUrl) {
        this.currentUser = currentUser;
        this.campaignApi = campaignApi;
        this.repository = repository;
        this.commissions = commissions;
        this.mapper = mapper;
        this.publicBaseUrl = publicBaseUrl;
    }

    public Page<PublisherPerformanceResponse> publisher(int page, int size) {
        Long publisherId = currentUser.requirePublisherProfileId();
        var participations = repository.findByPublisherId(publisherId, pageable(page, size));
        var ids = participations.getContent().stream().map(p -> p.getId()).toList();
        var metrics = metrics(ids, false);
        return participations.map(
                p ->
                        new PublisherPerformanceResponse(
                                p.getId(),
                                p.getCampaignId(),
                                p.isActive(),
                                UriComponentsBuilder.fromUriString(publicBaseUrl)
                                        .pathSegment("r", p.getCode())
                                        .build()
                                        .toUriString(),
                                metrics.get(p.getId()).response()));
    }

    public Page<AdvertiserPerformanceResponse> advertiser(int page, int size) {
        Long advertiserId = currentUser.requireAdvertiserProfileId();
        var campaigns = campaignApi.getAdvertiserCampaigns(advertiserId, pageable(page, size));
        var ids = campaigns.getContent().stream().map(CampaignSummary::campaignId).toList();
        var metrics = metrics(ids, true);
        return campaigns.map(c -> advertiserResponse(c, metrics.get(c.campaignId()).response()));
    }

    public AdvertiserPerformanceResponse campaign(Long campaignId) {
        requireOwnedCampaign(campaignId);
        CampaignSummary campaign = campaignApi.getCampaignSummary(campaignId);
        return advertiserResponse(
                campaign, metrics(java.util.List.of(campaignId), true).get(campaignId).response());
    }

    public Page<CommissionResponse> publisherCommissions(
            int page, int size, CommissionStatus status) {
        return commissions
                .findPublisherHistory(
                        currentUser.requirePublisherProfileId(), status, pageable(page, size))
                .map(mapper::toResponse);
    }

    public Page<CommissionResponse> campaignCommissions(
            Long campaignId, int page, int size, CommissionStatus status) {
        requireOwnedCampaign(campaignId);
        return commissions
                .findCampaignHistory(campaignId, status, pageable(page, size))
                .map(mapper::toResponse);
    }

    private void requireOwnedCampaign(Long campaignId) {
        Long advertiserId = currentUser.requireAdvertiserProfileId();
        if (!Objects.equals(
                campaignApi.getConversionPolicy(campaignId).advertiserId(), advertiserId)) {
            throw new ForbiddenOperationException();
        }
    }

    private AdvertiserPerformanceResponse advertiserResponse(
            CampaignSummary campaign, PerformanceMetrics metrics) {
        BigDecimal committed = metrics.pendingEarnings().add(metrics.validatedEarnings());
        return new AdvertiserPerformanceResponse(
                campaign.campaignId(),
                campaign.name(),
                campaign.budget(),
                committed,
                campaign.budget().subtract(committed),
                metrics);
    }

    private Map<Long, Totals> metrics(Collection<Long> ids, boolean campaign) {
        Map<Long, Totals> totals = new HashMap<>();
        ids.forEach(id -> totals.put(id, new Totals()));
        if (ids.isEmpty()) return totals;

        var clicks =
                campaign
                        ? repository.clicksByCampaignIds(ids)
                        : repository.clicksByParticipationIds(ids);
        var conversions =
                campaign
                        ? repository.conversionsByCampaignIds(ids)
                        : repository.conversionsByParticipationIds(ids);
        var earnings =
                campaign
                        ? repository.commissionsByCampaignIds(ids)
                        : repository.commissionsByParticipationIds(ids);
        clicks.forEach(
                row -> {
                    Totals t = totals.get(row.getGroupId());
                    t.clicks = row.getTotalClicks();
                    t.billable = row.getBillableClicks();
                });
        conversions.forEach(row -> totals.get(row.getGroupId()).conversions = row.getConversions());
        earnings.forEach(
                row -> {
                    Totals t = totals.get(row.getGroupId());
                    switch (row.getStatus()) {
                        case EN_ATTENTE -> t.pending = row.getTotalAmount();
                        case VALIDEE -> t.validated = row.getTotalAmount();
                        case REFUSEE -> t.rejected = row.getTotalAmount();
                    }
                });
        return totals;
    }

    private Pageable pageable(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException(
                    "pagination", "page must be >= 0 and size must be between 1 and 100");
        }
        return PageRequest.of(page, size, Sort.by("id").ascending());
    }

    private static class Totals {
        long clicks;
        long billable;
        long conversions;
        BigDecimal pending = new BigDecimal("0.00");
        BigDecimal validated = new BigDecimal("0.00");
        BigDecimal rejected = new BigDecimal("0.00");

        PerformanceMetrics response() {
            return new PerformanceMetrics(
                    clicks, billable, clicks - billable, conversions, pending, validated, rejected);
        }
    }
}
