package ma.youcode.affiliatlink.affiliate.dto;

import java.math.BigDecimal;

public record PerformanceMetrics(
        long totalClicks,
        long billableClicks,
        long nonBillableClicks,
        long conversions,
        BigDecimal pendingEarnings,
        BigDecimal validatedEarnings,
        BigDecimal rejectedAmount) {}
