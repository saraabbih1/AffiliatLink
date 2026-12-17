package ma.youcode.affiliatlink.common;

import java.math.BigDecimal;
import java.time.Instant;

/** Public cross-module event; offer never depends on affiliate implementation classes. */
public record BudgetEpuise(Long campaignId, BigDecimal remainingBudget, Instant occurredAt) {}
