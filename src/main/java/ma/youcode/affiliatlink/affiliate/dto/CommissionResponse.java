package ma.youcode.affiliatlink.affiliate.dto;

import ma.youcode.affiliatlink.affiliate.entity.CommissionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CommissionResponse(
        Long id,
        UUID clickId,
        Long conversionId,
        Long campaignId,
        Long publisherId,
        BigDecimal amount,
        CommissionStatus status,
        String rejectionReason,
        Instant createdAt,
        Instant decidedAt) {}
