package ma.youcode.affiliatlink.offer;

import java.math.BigDecimal;

public record CampaignPayoutTerms(
        Long campaignId,
        BigDecimal budget,
        CampaignPayoutModel payoutModel,
        BigDecimal payoutValue) {}
