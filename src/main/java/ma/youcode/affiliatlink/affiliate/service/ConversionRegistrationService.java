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

        // Étapes 5–6 : idempotence avant les autres contrôles.
        Optional<Conversion> existing =
                conversionRepository.findByAdvertiserIdAndOrderId(
                        advertiserId, orderId);

        if (existing.isPresent()) {
            return new ConversionResult(
                    conversionMapper.toResponse(existing.get()), false);
        }

        // Étapes 7–8 : retrouver le clic.
        Click click =
                clickRepository
                        .findById(request.clickId())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Click not found"));

        Long campaignId = click.getParticipation().getCampaignId();

        // Étape 9 : contrôler le propriétaire.
        CampaignConversionPolicy policy =
                campaignApi.getConversionPolicy(campaignId);

        if (!Objects.equals(policy.advertiserId(), advertiserId)) {
            throw new ForbiddenOperationException();
        }

        // Étape 10 : vérifier la fenêtre d'attribution configurable.
        Instant now = clock.instant();

        if (click.getCreatedAt()
                .plus(affiliateProperties.attributionWindow())
                .isBefore(now)) {

            throw new BusinessRuleException(
                    "The click attribution window has expired");
        }

        // Étape 11 : vérifier le type de conversion.
        boolean allowed =
                switch (request.type()) {
                    case SIGNUP -> policy.signupAllowed();
                    case SALE -> policy.saleAllowed();
                };

        if (!allowed) {
            throw new BusinessRuleException(
                    "Conversion type is not compatible with the campaign");
        }

        // Étapes 12–14 : calcul et contrôle du budget sous verrou.
        BudgetReservation reservation =
                budgetService.reserveForConversion(
                        campaignId, request.type(), request.saleAmount());

        // Étape 15 : enregistrer conversion et commission.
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

        // Étape 16 : signaler l'épuisement du budget.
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