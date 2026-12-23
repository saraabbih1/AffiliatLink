package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.entity.Click;
import ma.youcode.affiliatlink.affiliate.entity.Commission;
import ma.youcode.affiliatlink.affiliate.entity.Participation;
import ma.youcode.affiliatlink.affiliate.repository.ClickRepository;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.affiliate.repository.ParticipationRepository;
import ma.youcode.affiliatlink.affiliate.security.IpHasher;
import ma.youcode.affiliatlink.common.BudgetEpuise;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignTrackingTarget;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class TrackingService {

    private static final Logger log =
            LoggerFactory.getLogger(TrackingService.class);

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final CampaignApi campaignApi;
    private final IpHasher ipHasher;
    private final Clock clock;
    private final BudgetService budgetService;
    private final CommissionRepository commissionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AffiliateProperties affiliateProperties;

    private ma.youcode.affiliatlink.common.BusinessMetrics metrics;

    @org.springframework.beans.factory.annotation.Autowired
    public void setMetrics(ma.youcode.affiliatlink.common.BusinessMetrics metrics) {
        this.metrics = metrics;
    }

    public TrackingService(
            ParticipationRepository participationRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            IpHasher ipHasher,
            Clock clock,
            BudgetService budgetService,
            CommissionRepository commissionRepository,
            ApplicationEventPublisher eventPublisher,
            AffiliateProperties affiliateProperties) {

        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.ipHasher = ipHasher;
        this.clock = clock;
        this.budgetService = budgetService;
        this.commissionRepository = commissionRepository;
        this.eventPublisher = eventPublisher;
        this.affiliateProperties = affiliateProperties;
    }

    public URI track(String code, String ipAddress) {

        Long campaignId =
                participationRepository
                        .findCampaignIdByCode(code)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Affiliate link not found or inactive"));

        try {
            campaignApi.getActivePayoutTermsForUpdate(campaignId);
        } catch (BusinessRuleException exception) {
            throw new ResourceNotFoundException(
                    "The campaign is not active");
        }

        Participation participation =
                participationRepository
                        .findByCodeForTracking(code)
                        .filter(Participation::isActive)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Affiliate link not found or inactive"));

        CampaignTrackingTarget target =
                campaignApi.getTrackingTarget(participation.getCampaignId());

        if (!target.active()) {
            throw new ResourceNotFoundException(
                    "The campaign is not active");
        }

        URI landingUri = parseLandingUrl(target.landingUrl());

        String ipHash = ipHasher.hash(ipAddress);

        Instant now = clock.instant();

        Instant cutoff = now.minus(affiliateProperties.dedupWindow());

        boolean recentBillableClick =
                clickRepository.existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                        participation.getId(), ipHash, cutoff);

        Click click = new Click(
                participation, ipHash, !recentBillableClick, now);

        Click savedClick = clickRepository.saveAndFlush(click);

        registerCpcCommission(savedClick, now);

        URI destination = UriComponentsBuilder.fromUri(landingUri)
                .replaceQueryParam(
                        "aff_click_id", savedClick.getId().toString())
                .build(true)
                .toUri();

        log.atInfo()
                .addKeyValue("event", "affiliate.click")
                .addKeyValue("billable", savedClick.isBillable())
                .log("Affiliate click recorded");

        if (metrics != null) metrics.click(savedClick.isBillable());
        return destination;
    }

    private void registerCpcCommission(Click click, Instant createdAt) {

        if (!click.isBillable()) {
            return;
        }

        Long campaignId = click.getParticipation().getCampaignId();

        Optional<BudgetReservation> prepared;

        try {
            prepared = budgetService.reserveForClick(campaignId);
        } catch (BusinessRuleException exception) {
            throw new ResourceNotFoundException(
                    "The campaign cannot fund another click");
        }

        if (prepared.isEmpty()) {
            return;
        }

        BudgetReservation reservation = prepared.get();

        Commission commission =
                Commission.forClick(
                        click, reservation.amount(), createdAt);

        commissionRepository.saveAndFlush(commission);
        if (metrics != null) metrics.commission("CPC");

        log.atInfo()
                .addKeyValue("event", "affiliate.commission.created")
                .addKeyValue("source", "click")
                .log("Commission created");

        if (reservation.exhausted()) {
            eventPublisher.publishEvent(
                    new BudgetEpuise(
                            campaignId,
                            reservation.remainingBudget(),
                            clock.instant()));
        }
    }

    private URI parseLandingUrl(String landingUrl) {

        if (landingUrl == null || landingUrl.isBlank()) {
            throw new BusinessRuleException(
                    "The offer landing URL is missing");
        }

        final URI uri;

        try {
            uri = URI.create(landingUrl);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(
                    "The offer landing URL is invalid");
        }

        boolean httpUrl =
                "http".equalsIgnoreCase(uri.getScheme())
                        || "https".equalsIgnoreCase(uri.getScheme());

        if (!httpUrl || uri.getHost() == null) {
            throw new BusinessRuleException(
                    "The offer landing URL must be an absolute HTTP or HTTPS URL");
        }

        return URI.create(uri.toASCIIString());
    }
}
