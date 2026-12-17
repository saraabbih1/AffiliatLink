package ma.youcode.affiliatlink.affiliate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.entity.*;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.offer.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {
    @Mock CampaignApi api;
    @Mock CommissionRepository commissions;

    private BudgetService service() {
        return new BudgetService(api, commissions);
    }

    private void terms(CampaignPayoutModel model, String payout, String committed) {
        when(api.getActivePayoutTermsForUpdate(4L))
                .thenReturn(
                        new CampaignPayoutTerms(
                                4L, new BigDecimal("1000"), model, new BigDecimal(payout)));
        if (committed != null)
            when(commissions.sumCommittedAmount(4L, CommissionStatus.REFUSEE))
                    .thenReturn(new BigDecimal(committed));
    }

    @Test
    void clickInCpaDoesNotCreateACommission() {
        terms(CampaignPayoutModel.CPA_FIXED, "50", null);
        assertThat(service().reserveForClick(4L)).isEmpty();
        verifyNoInteractions(commissions);
    }

    @Test
    void cpcExhaustsBudgetWhenNextClickCannotBeFunded() {
        terms(CampaignPayoutModel.CPC, "400", "400");
        var r = service().reserveForClick(4L).orElseThrow();
        assertThat(r.amount()).isEqualByComparingTo("400");
        assertThat(r.remainingBudget()).isEqualByComparingTo("200");
        assertThat(r.exhausted()).isTrue();
    }

    @Test
    void consumesExactlyLastFixedCommission() {
        terms(CampaignPayoutModel.CPA_FIXED, "50", "950");
        var r = service().reserveForConversion(4L, ConversionType.SALE, null);
        assertThat(r.remainingBudget()).isZero();
        assertThat(r.exhausted()).isTrue();
    }

    @Test
    void preventsOverspending() {
        terms(CampaignPayoutModel.CPA_FIXED, "50", "960");
        assertThatThrownBy(() -> service().reserveForConversion(4L, ConversionType.SALE, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void calculatesPercentageWithMoneyRounding() {
        terms(CampaignPayoutModel.CPA_PERCENT, "10", "0");
        var r = service().reserveForConversion(4L, ConversionType.SALE, new BigDecimal("123.45"));
        assertThat(r.amount()).isEqualByComparingTo("12.35");
        assertThat(r.remainingBudget()).isEqualByComparingTo("987.65");
        assertThat(r.exhausted()).isFalse();
    }

    @Test
    void requiresAmountForPercentage() {
        terms(CampaignPayoutModel.CPA_PERCENT, "10", null);
        assertThatThrownBy(() -> service().reserveForConversion(4L, ConversionType.SALE, null))
                .isInstanceOf(ma.youcode.affiliatlink.common.InvalidRequestException.class);
    }

    @Test
    void allowsRoundedZeroPercentage() {
        terms(CampaignPayoutModel.CPA_PERCENT, "1", "0");
        assertThat(
                        service()
                                .reserveForConversion(
                                        4L, ConversionType.SALE, new BigDecimal("0.01"))
                                .amount())
                .isZero();
    }

    @Test
    void cplPaysSignup() {
        terms(CampaignPayoutModel.CPL, "20", "0");
        assertThat(service().reserveForConversion(4L, ConversionType.SIGNUP, null).amount())
                .isEqualByComparingTo("20");
    }

    @Test
    void rejectsIncompatibleConversion() {
        terms(CampaignPayoutModel.CPC, "5", null);
        assertThatThrownBy(() -> service().reserveForConversion(4L, ConversionType.SALE, null))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(commissions);
    }

    @Test
    void propagatesStoppedCampaignBeforeReadingCommittedBudget() {
        when(api.getActivePayoutTermsForUpdate(4L)).thenThrow(new BusinessRuleException("paused"));
        assertThatThrownBy(() -> service().reserveForClick(4L))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(commissions);
    }
}
