package ma.youcode.affiliatlink.offer;

import java.util.List;

public record AdvertiserCampaignsPaused(Long advertiserId, List<Long> campaignIds) {
}
