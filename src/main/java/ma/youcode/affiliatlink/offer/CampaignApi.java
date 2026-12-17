package ma.youcode.affiliatlink.offer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CampaignApi {

    CampaignSummary getCampaignSummary(Long campaignId);

    boolean isCampaignActive(Long campaignId);

    CampaignTrackingTarget getTrackingTarget(Long campaignId);

    CampaignConversionPolicy getConversionPolicy(Long campaignId);

    CampaignPayoutTerms getPayoutTermsForUpdate(Long campaignId);

    CampaignPayoutTerms getActivePayoutTermsForUpdate(Long campaignId);

    Page<CampaignSummary> getAdvertiserCampaigns(Long advertiserId, Pageable pageable);
}
