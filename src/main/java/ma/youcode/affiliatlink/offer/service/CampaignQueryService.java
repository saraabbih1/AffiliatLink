package ma.youcode.affiliatlink.offer.service;

import jakarta.persistence.EntityManager;

import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignConversionPolicy;
import ma.youcode.affiliatlink.offer.CampaignPayoutModel;
import ma.youcode.affiliatlink.offer.CampaignPayoutTerms;
import ma.youcode.affiliatlink.offer.CampaignSummary;
import ma.youcode.affiliatlink.offer.CampaignTrackingTarget;
import ma.youcode.affiliatlink.offer.entity.Campaign;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.offer.entity.enums.PayoutModel;
import ma.youcode.affiliatlink.offer.repository.CampaignRepository;
import ma.youcode.affiliatlink.profile.ProfileApi;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CampaignQueryService implements CampaignApi {

    private final EntityManager entityManager;

    private final CampaignRepository campaignRepository;

    private final ProfileApi profileApi;

    public CampaignQueryService(
            CampaignRepository campaignRepository,
            ProfileApi profileApi,
            EntityManager entityManager) {
        this.campaignRepository = campaignRepository;
        this.profileApi = profileApi;
        this.entityManager = entityManager;
    }

    @Override
    public boolean isCampaignActive(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);

        return spendAllowed(campaign);
    }

    @Override
    public CampaignTrackingTarget getTrackingTarget(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);

        return new CampaignTrackingTarget(
                campaign.getId(), campaign.getOffer().getLandingUrl(), spendAllowed(campaign));
    }

    @Override
    public CampaignConversionPolicy getConversionPolicy(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);
        PayoutModel model = campaign.getPayoutModel();

        boolean signupAllowed = model == PayoutModel.CPL;

        boolean saleAllowed = model == PayoutModel.CPA_FIXED || model == PayoutModel.CPA_PERCENT;

        return new CampaignConversionPolicy(
                campaign.getId(),
                campaign.getOffer().getAdvertiserId(),
                signupAllowed,
                saleAllowed);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = false)
    public CampaignPayoutTerms getPayoutTermsForUpdate(Long campaignId) {
        Campaign campaign =
                campaignRepository
                        .findByIdForBudgetUpdate(campaignId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Campaign not found with id: " + campaignId));

        // A previous ownership lookup may have loaded an older managed instance before this lock.
        entityManager.refresh(campaign);
        return payoutTerms(campaign);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = false)
    public CampaignPayoutTerms getActivePayoutTermsForUpdate(Long campaignId) {
        Campaign campaign =
                campaignRepository
                        .findByIdForBudgetUpdate(campaignId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Campaign not found with id: " + campaignId));
        entityManager.refresh(campaign);
        if (!spendAllowed(campaign)) {
            throw new BusinessRuleException("The campaign or its advertiser is not ACTIVE");
        }
        return payoutTerms(campaign);
    }

    private boolean spendAllowed(Campaign campaign) {
        return campaign.getStatus() == CampaignStatus.ACTIVE
                && profileApi.isAdvertiserActive(campaign.getOffer().getAdvertiserId());
    }

    private CampaignPayoutTerms payoutTerms(Campaign campaign) {
        CampaignPayoutModel model = CampaignPayoutModel.valueOf(campaign.getPayoutModel().name());
        return new CampaignPayoutTerms(
                campaign.getId(), campaign.getBudget(), model, campaign.getPayoutValue());
    }

    @Override
    public Page<CampaignSummary> getAdvertiserCampaigns(Long advertiserId, Pageable pageable) {
        return campaignRepository
                .findByOffer_AdvertiserId(advertiserId, pageable)
                .map(
                        campaign ->
                                new CampaignSummary(
                                        campaign.getId(),
                                        campaign.getName(),
                                        campaign.getBudget()));
    }

    @Override
    public CampaignSummary getCampaignSummary(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);
        return new CampaignSummary(campaign.getId(), campaign.getName(), campaign.getBudget());
    }

    private Campaign findCampaign(Long campaignId) {
        return campaignRepository
                .findById(campaignId)
                .orElseThrow(
                        () ->
                                new ResourceNotFoundException(
                                        "Campaign not found with id: " + campaignId));
    }
}
