package ma.youcode.affiliatlink.offer.service;

import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.InvalidRequestException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.offer.AdvertiserCampaignsPaused;
import ma.youcode.affiliatlink.offer.CampaignStopped;
import ma.youcode.affiliatlink.offer.dto.*;
import ma.youcode.affiliatlink.offer.entity.*;
import ma.youcode.affiliatlink.offer.entity.enums.*;
import ma.youcode.affiliatlink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatlink.offer.repository.*;
import ma.youcode.affiliatlink.profile.ProfileApi;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class CampaignService {

    private ma.youcode.affiliatlink.common.BusinessMetrics metrics;

    @org.springframework.beans.factory.annotation.Autowired
    public void setMetrics(ma.youcode.affiliatlink.common.BusinessMetrics metrics) {
        this.metrics = metrics;
    }

    private static final Logger log =
            LoggerFactory.getLogger(CampaignService.class);

    private final CampaignRepository campaignRepository;
    private final OfferRepository offerRepository;
    private final CampaignMapper campaignMapper;
    private final ProfileApi profileApi;
    private final ApplicationEventPublisher eventPublisher;
    private final CurrentActor currentActor;

    public CampaignService(
            CampaignRepository campaignRepository,
            OfferRepository offerRepository,
            CampaignMapper campaignMapper,
            ProfileApi profileApi,
            ApplicationEventPublisher eventPublisher,
            CurrentActor currentActor) {

        this.campaignRepository = campaignRepository;
        this.offerRepository = offerRepository;
        this.campaignMapper = campaignMapper;
        this.profileApi = profileApi;
        this.eventPublisher = eventPublisher;
        this.currentActor = currentActor;
    }

    @Transactional
    public CampaignResponse createCampaign(
            Long offerId, CreateCampaignRequest request) {

        Offer offer = lockOffer(offerId);

        currentActor.requireOwnership(offer.getAdvertiserId());
        profileApi.requireActiveAdvertiser(offer.getAdvertiserId());

        validateCampaign(request);

        Campaign campaign = campaignMapper.toEntity(request, offerId);
        campaign.setOffer(offer);

        Campaign saved = campaignRepository.saveAndFlush(campaign);

        log.atInfo()
                .addKeyValue("event", "campaign.created")
                .log("Campaign created");

        return campaignMapper.toResponse(saved);
    }

    private void validateCampaign(CreateCampaignRequest request) {

        if (request == null
                || request.name() == null
                || request.name().isBlank()
                || request.name().length() > 150) {

            throw new InvalidRequestException(
                    "name",
                    "Campaign name is required and cannot exceed 150 characters");
        }

        if (request.startDate() == null || request.endDate() == null) {
            throw new InvalidRequestException(
                    "dates", "Campaign dates are required");
        }

        if (!request.endDate().isAfter(request.startDate())) {
            throw new InvalidRequestException(
                    "endDate", "End date must be after start date");
        }

        if (request.budget() == null || request.budget().signum() <= 0) {
            throw new InvalidRequestException(
                    "budget", "Budget must be greater than zero");
        }

        if (request.payoutModel() == null || request.payoutValue() == null) {
            throw new InvalidRequestException(
                    "payoutModel", "Payout model and value are required");
        }

        PayoutModel model =
                campaignMapper.toPayoutModel(request.payoutModel());

        BigDecimal value = request.payoutValue();

        if (model == PayoutModel.CPA_PERCENT) {

            if (value.signum() < 0
                    || value.compareTo(new BigDecimal("100")) > 0) {

                throw new InvalidRequestException(
                        "payoutValue",
                        "CPA percentage must be between 0 and 100");
            }

        } else if (value.signum() <= 0) {

            throw new InvalidRequestException(
                    "payoutValue", "Payout value must be greater than zero");
        }
    }

    @Transactional
    public CampaignResponse updateCampaignStatus(
            Long campaignId, UpdateCampaignStatusRequest request) {

        if (request == null || request.status() == null) {
            throw new InvalidRequestException(
                    "status", "New status is required");
        }

        Long offerId =
                campaignRepository
                        .findOfferIdById(campaignId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Campaign not found"));

        Offer offer = lockOffer(offerId);

        currentActor.requireOwnership(offer.getAdvertiserId());
        profileApi.requireActiveAdvertiser(offer.getAdvertiserId());

        Campaign campaign =
                campaignRepository
                        .findByIdForBudgetUpdate(campaignId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Campaign not found"));

        try {
            campaign.validateStatusChange(
                    request.status(), LocalDate.now());

        } catch (BusinessRuleException exception) {

            log.atWarn()
                    .addKeyValue("event", "campaign.status.refused")
                    .addKeyValue("requested_status", request.status().name())
                    .log("Refused campaign status transition");

            throw exception;
        }

        if (request.status() == CampaignStatus.ACTIVE) {

            List<Campaign> previous =
                    campaignRepository.findByOfferIdAndStatusExcluding(
                            offerId,
                            CampaignStatus.ACTIVE,
                            campaignId);

            previous.forEach(
                    active -> active.changeStatus(CampaignStatus.PAUSED));

            campaignRepository.saveAllAndFlush(previous);

            previous.forEach(this::publishStopped);

            logPause("campaign_replaced", previous.size());
        }

        campaign.changeStatus(request.status());

        Campaign saved = campaignRepository.saveAndFlush(campaign);

        if (request.status() == CampaignStatus.PAUSED
                || request.status() == CampaignStatus.ENDED) {

            publishStopped(saved);
        }

        if (request.status() == CampaignStatus.PAUSED) {
            logPause("manual", 1);
        }

        log.atInfo()
                .addKeyValue("event", "campaign.status.changed")
                .addKeyValue("status", request.status().name())
                .log("Campaign status changed");

        return campaignMapper.toResponse(saved);
    }

    public List<CampaignResponse> getCampaignsByStatus(
            CampaignStatus status) {

        if (status == null) {
            throw new InvalidRequestException(
                    "status", "Campaign status is required");
        }

        return campaignRepository.findByStatus(status)
                .stream()
                .map(campaignMapper::toResponse)
                .toList();
    }

    @Transactional
    public void pauseActiveCampaignsForAdvertiser(Long advertiserId) {

        List<Long> pausedIds = new ArrayList<>();

        for (Long offerId :
                offerRepository.findOfferIdsByAdvertiserId(advertiserId)
                        .stream()
                        .sorted()
                        .toList()) {

            lockOffer(offerId);

            List<Campaign> campaigns =
                    campaignRepository.findByOfferIdAndStatus(
                            offerId, CampaignStatus.ACTIVE);

            campaigns.forEach(campaign -> {

                campaign.changeStatus(CampaignStatus.PAUSED);

                pausedIds.add(campaign.getId());

                publishStopped(campaign);
            });

            campaignRepository.saveAll(campaigns);
        }

        if (!pausedIds.isEmpty()) {

            eventPublisher.publishEvent(
                    new AdvertiserCampaignsPaused(
                            advertiserId, List.copyOf(pausedIds)));
        }

        logPause("profile_suspended", pausedIds.size());
        if (metrics != null) metrics.pauses("advertiser_suspendu", pausedIds.size());
    }

    @Transactional
    public void pauseForExhaustedBudget(Long campaignId) {

        Long offerId =
                campaignRepository
                        .findOfferIdById(campaignId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Campaign not found"));

        lockOffer(offerId);

        Campaign campaign =
                campaignRepository
                        .findByIdForBudgetUpdate(campaignId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Campaign not found"));

        if (campaign.getStatus() == CampaignStatus.ACTIVE) {

            campaign.changeStatus(CampaignStatus.PAUSED);

            campaignRepository.saveAndFlush(campaign);

            publishStopped(campaign);

            logPause("budget_exhausted", 1);
            if (metrics != null) metrics.pauses("budget_epuise", 1);
        }
    }

    private void publishStopped(Campaign campaign) {

        eventPublisher.publishEvent(
                new CampaignStopped(
                        campaign.getId(),
                        campaign.getStatus().name(),
                        Instant.now()));
    }

    private Offer lockOffer(Long id) {

        return offerRepository
                .findByIdForUpdate(id)
                .orElseThrow(
                        () -> new ResourceNotFoundException(
                                "Offer not found"));
    }

    private void logPause(String cause, int count) {

        if (count > 0) {

            log.atInfo()
                    .addKeyValue("event", "affiliate.campaign.paused")
                    .addKeyValue("cause", cause)
                    .addKeyValue("count", count)
                    .log("Campaign paused");
        }
    }
}
