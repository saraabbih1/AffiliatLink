package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.entity.Click;
import ma.youcode.affiliatlink.affiliate.entity.Commission;
import ma.youcode.affiliatlink.affiliate.entity.Conversion;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.ClickRepository;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.affiliate.repository.ConversionRepository;
import ma.youcode.affiliatlink.common.BudgetEpuise;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignConversionPolicy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

@Service
public class ConversionRegistrationService {

    private ma.youcode.affiliatlink.common.BusinessMetrics metrics;

    @org.springframework.beans.factory.annotation.Autowired
    public void setMetrics(ma.youcode.affiliatlink.common.BusinessMetrics metrics) {
        this.metrics = metrics;
    }

    private static final Logger log =
            LoggerFactory.getLogger(ConversionRegistrationService.class);

    private final ConversionRepository conversionRepository;
    private final ClickRepository clickRepository;
    private final CampaignApi campaignApi;
    private final ConversionMapper conversionMapper;
    private final Clock clock;
    private final BudgetService budgetService;
    private final CommissionRepository commissionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AffiliateProperties affiliateProperties;

    public ConversionRegistrationService(
            ConversionRepository conversionRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            ConversionMapper conversionMapper,
            Clock clock,
            BudgetService budgetService,
            CommissionRepository commissionRepository,
            ApplicationEventPublisher eventPublisher,
            AffiliateProperties affiliateProperties) {

        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.conversionMapper = conversionMapper;
        this.clock = clock;
        this.budgetService = budgetService;
        this.commissionRepository = commissionRepository;
        this.eventPublisher = eventPublisher;
        this.affiliateProperties = affiliateProperties;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public ConversionResult register(
            Long advertiserId, String orderId, PostbackRequest request) {

        // Etapes 5-6 : verifier l'idempotence.
        Optional<Conversion> existing =
                conversionRepository.findByAdvertiserIdAndOrderId(
                        advertiserId, orderId);

        if (existing.isPresent()) {
            return new ConversionResult(
                    conversionMapper.toResponse(existing.get()), false);
        }

        // Etapes 7-8 : retrouver le clic.
        Click click =
                clickRepository
                        .findById(request.clickId())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Click not found"));

        Long campaignId = click.getParticipation().getCampaignId();

        // Etape 9 : controler le proprietaire.
        CampaignConversionPolicy policy =
                campaignApi.getConversionPolicy(campaignId);

        if (!Objects.equals(policy.advertiserId(), advertiserId)) {
            throw new ForbiddenOperationException();
        }

        // Etape 10 : verifier la fenetre d'attribution configurable.
        Instant now = clock.instant();

        if (click.getCreatedAt()
                .plus(affiliateProperties.attributionWindow())
                .isBefore(now)) {

            throw new BusinessRuleException(
                    "The click attribution window has expired");
        }

        // Etape 11 : verifier le type de conversion.
        boolean allowed =
                switch (request.type()) {
                    case SIGNUP -> policy.signupAllowed();
                    case SALE -> policy.saleAllowed();
                };

        if (!allowed) {
            throw new BusinessRuleException(
                    "Conversion type is not compatible with the campaign");
        }

        // Etapes 12-14 : calcul et controle du budget sous verrou.
        BudgetReservation reservation =
                budgetService.reserveForConversion(
                        campaignId, request.type(), request.saleAmount());

        // Etape 15 : enregistrer la conversion et la commission.
        Conversion conversion =
                new Conversion(
                        click,
                        advertiserId,
                        orderId,
                        request.type(),
                        request.saleAmount(),
                        now);

        Conversion saved = conversionRepository.saveAndFlush(conversion);

        Commission commission =
                Commission.forConversion(saved, reservation.amount(), now);

        commissionRepository.saveAndFlush(commission);
        if (metrics != null) metrics.commission(request.type() == ma.youcode.affiliatlink.affiliate.entity.ConversionType.SIGNUP ? "CPL" : "CPA");

        log.atInfo()
                .addKeyValue("event", "affiliate.commission.created")
                .addKeyValue("source", "conversion")
                .addKeyValue("conversion_type", request.type().name())
                .log("Commission created");

        // Etape 16 : signaler l'epuisement du budget.
        if (reservation.exhausted()) {
            eventPublisher.publishEvent(
                    new BudgetEpuise(
                            campaignId,
                            reservation.remainingBudget(),
                            clock.instant()));
        }

        return new ConversionResult(
                conversionMapper.toResponse(saved), true);
    }
}
