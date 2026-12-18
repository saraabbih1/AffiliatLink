package ma.youcode.affiliatlink.affiliate.dto;

import ma.youcode.affiliatlink.affiliate.entity.ConversionType;

import java.time.Instant;
import java.util.UUID;

public record ConversionResponse(
        Long id,
        UUID clickId,
        Long advertiserId,
        String orderId,
        ConversionType type,
        Instant createdAt) {}
