package ma.youcode.affiliatlink.offer;

import java.time.Instant;

public record CampaignStopped(Long campaignId, String status, Instant occurredAt) {}
