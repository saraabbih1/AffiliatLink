package ma.youcode.affiliatlink.offer.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import jakarta.validation.constraints.*;

public record CreateCampaignRequest(
        @NotBlank @Size(max = 150) String name,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal budget,
        @NotBlank String payoutModel,
        @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal payoutValue
) {
}
