package ma.youcode.affiliatlink.affiliate.dto;

import java.time.Instant;

public record ParticipationResponse(
        Long id,
        Long publisherId,
        Long campaignId,
        String code,
        String affiliateLink,
        boolean active,
        Instant createdAt) {}
