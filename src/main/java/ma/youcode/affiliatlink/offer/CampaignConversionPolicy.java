package ma.youcode.affiliatlink.offer;

public record CampaignConversionPolicy(
        Long campaignId, Long advertiserId, boolean signupAllowed, boolean saleAllowed) {}
