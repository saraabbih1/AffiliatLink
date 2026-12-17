package ma.youcode.affiliatlink.affiliate.entity;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;

import static org.assertj.core.api.Assertions.*;

import ma.youcode.affiliatlink.common.BusinessRuleException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.UUID;

class AffiliateRulesTest {
    @Test
    void createsIndependentUnpredictableParticipationCodes() {
        Participation a = new Participation(7L, 4L), b = new Participation(8L, 4L);
        assertThat(UUID.fromString(a.getCode())).isNotEqualTo(UUID.fromString(b.getCode()));
        assertThat(a.isActive()).isTrue();
        a.deactivate();
        a.deactivate();
        assertThat(a.isActive()).isFalse();
    }

    @Test
    void rejectsMissingOrNonPositiveProfileAndCampaignIds() {
        for (Long bad : new Long[] {null, 0L, -1L}) {
            assertThatIllegalArgumentException().isThrownBy(() -> new Participation(bad, 4L));
            assertThatIllegalArgumentException().isThrownBy(() -> new Participation(7L, bad));
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "127.0.0.1", "abc"})
    void storesOnlyACompleteIpHash(String hash) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Click(participation(), hash, true, NOW));
    }

    @Test
    void preventsCommissionForNonBillableClick() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Commission.forClick(click(false), BigDecimal.ONE, NOW));
    }

    @Test
    void approvesPendingCommissionAndKeepsAmount() {
        Commission c = commission();
        c.approve(NOW.plusSeconds(1));
        assertThat(c.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(c.getAmount()).isEqualByComparingTo("50.00");
        assertThat(c.getRejectionReason()).isNull();
        assertThat(c.getDecidedAt()).isEqualTo(NOW.plusSeconds(1));
    }

    @Test
    void refusalStoresTrimmedReasonAndIsTerminal() {
        Commission c = commission();
        c.reject("  commande annulée  ", NOW);
        assertThat(c.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(c.getRejectionReason()).isEqualTo("commande annulée");
        assertThatThrownBy(() -> c.approve(NOW.plusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> c.reject("autre", NOW.plusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(c.getRejectionReason()).isEqualTo("commande annulée");
        assertThat(c.getDecidedAt()).isEqualTo(NOW);
    }

    @Test
    void approvalIsTerminalToo() {
        Commission c = commission();
        c.approve(NOW);
        assertThatThrownBy(() -> c.approve(NOW.plusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> c.reject("annulée", NOW.plusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void requiresARejectionReason(String reason) {
        Commission c = commission();
        assertThatIllegalArgumentException().isThrownBy(() -> c.reject(reason, NOW));
        assertThat(c.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
    }

    @Test
    void enforcesReasonLengthAndKeepsPendingState() {
        Commission c = commission();
        assertThatIllegalArgumentException().isThrownBy(() -> c.reject("x".repeat(501), NOW));
        assertThat(c.getDecidedAt()).isNull();
        c.reject("x".repeat(500), NOW);
        assertThat(c.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
    }

    @Test
    void supportsZeroRoundedPercentageCommissionButNeverNegative() {
        assertThat(Commission.forConversion(conversion(), BigDecimal.ZERO, NOW).getAmount())
                .isZero();
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () -> Commission.forConversion(conversion(), new BigDecimal("-1"), NOW));
    }

    @Test
    void validatesConversionSaleAmountAndTrimsOrderNumber() {
        Conversion c =
                new Conversion(
                        click(true),
                        15L,
                        "  CMD-7  ",
                        ConversionType.SALE,
                        new BigDecimal("12.34"),
                        NOW);
        assertThat(c.getOrderId()).isEqualTo("CMD-7");
        assertThat(c.getSaleAmount()).isEqualByComparingTo("12.34");
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () ->
                                new Conversion(
                                        click(true),
                                        15L,
                                        "CMD",
                                        ConversionType.SIGNUP,
                                        BigDecimal.ONE,
                                        NOW));
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () ->
                                new Conversion(
                                        click(true),
                                        15L,
                                        "CMD",
                                        ConversionType.SALE,
                                        BigDecimal.ZERO,
                                        NOW));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Conversion(click(true), 15L, " ", ConversionType.SALE, NOW));
    }
}
