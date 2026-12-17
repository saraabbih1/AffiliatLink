package ma.youcode.affiliatlink.affiliate.dto;

import static org.assertj.core.api.Assertions.*;

import jakarta.validation.*;

import ma.youcode.affiliatlink.affiliate.entity.ConversionType;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

class AffiliateDtoValidationTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsMissingClickOrderAndType() {
        assertThat(validator.validate(new PostbackRequest(null, " ", null, null))).hasSize(3);
    }

    @Test
    void allowsValidFixedSaleWithoutAmount() {
        assertThat(
                        validator.validate(
                                new PostbackRequest(
                                        UUID.randomUUID(), "CMD-1", ConversionType.SALE, null)))
                .isEmpty();
    }

    @Test
    void rejectsTooPreciseSaleAmount() {
        assertThat(
                        validator.validate(
                                new PostbackRequest(
                                        UUID.randomUUID(),
                                        "CMD-1",
                                        ConversionType.SALE,
                                        new BigDecimal("1.001"))))
                .isNotEmpty();
    }

    @Test
    void rejectsAbsentBlankOrTooLongReason() {
        for (String reason : new String[] {null, "", " ", "x".repeat(501)})
            assertThat(validator.validate(new RejectCommissionRequest(reason))).isNotEmpty();
        assertThat(validator.validate(new RejectCommissionRequest("commande annulée"))).isEmpty();
    }
}
