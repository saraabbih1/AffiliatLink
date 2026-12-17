package ma.youcode.affiliatlink.affiliate.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import ma.youcode.affiliatlink.affiliate.entity.ConversionType;

import java.math.BigDecimal;
import java.util.UUID;

public record PostbackRequest(
        @NotNull UUID clickId,
        @NotBlank @Size(max = 100) String orderId,
        @NotNull ConversionType type,
        @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal saleAmount) {

    @AssertTrue(message = "saleAmount is only allowed for SALE")
    public boolean isSaleAmountCompatible() {
        return saleAmount == null || type == ConversionType.SALE;
    }
}
