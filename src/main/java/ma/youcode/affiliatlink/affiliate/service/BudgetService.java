package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.entity.CommissionStatus;
import ma.youcode.affiliatlink.affiliate.entity.ConversionType;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.InvalidRequestException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignPayoutModel;
import ma.youcode.affiliatlink.offer.CampaignPayoutTerms;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class BudgetService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final CampaignApi campaignApi;
    private final CommissionRepository commissionRepository;

    public BudgetService(CampaignApi campaignApi, CommissionRepository commissionRepository) {
        this.campaignApi = campaignApi;
        this.commissionRepository = commissionRepository;
    }

    public Optional<BudgetReservation> reserveForClick(Long campaignId) {
        CampaignPayoutTerms terms = campaignApi.getActivePayoutTermsForUpdate(campaignId);

        if (terms.payoutModel() != CampaignPayoutModel.CPC) {
            return Optional.empty();
        }

        return Optional.of(reserve(terms, terms.payoutValue()));
    }

    public BudgetReservation reserveForConversion(
            Long campaignId, ConversionType type, BigDecimal saleAmount) {
        CampaignPayoutTerms terms = campaignApi.getActivePayoutTermsForUpdate(campaignId);

        boolean compatible =
                switch (terms.payoutModel()) {
                    case CPC -> false;
                    case CPL -> type == ConversionType.SIGNUP;
                    case CPA_FIXED, CPA_PERCENT -> type == ConversionType.SALE;
                };

        if (!compatible) {
            throw new BusinessRuleException("Conversion type is not compatible with the campaign");
        }

        BigDecimal amount = terms.payoutValue();

        if (terms.payoutModel() == CampaignPayoutModel.CPA_PERCENT) {
            if (saleAmount == null || saleAmount.signum() <= 0) {
                throw new InvalidRequestException(
                        "saleAmount", "A positive sale amount is required for CPA_PERCENT");
            }

            amount =
                    saleAmount
                            .multiply(terms.payoutValue())
                            .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        }

        return reserve(terms, amount);
    }

    private BudgetReservation reserve(CampaignPayoutTerms terms, BigDecimal calculatedAmount) {
        BigDecimal amount = calculatedAmount.setScale(2, RoundingMode.HALF_UP);

        boolean percentage = terms.payoutModel() == CampaignPayoutModel.CPA_PERCENT;

        if (amount.signum() < 0 || (!percentage && amount.signum() == 0)) {
            throw new BusinessRuleException("Campaign payout amount is invalid");
        }

        BigDecimal committed =
                commissionRepository.sumCommittedAmount(
                        terms.campaignId(), CommissionStatus.REFUSEE);

        BigDecimal available = terms.budget().subtract(committed);

        if (available.compareTo(amount) < 0) {
            throw new BusinessRuleException("Campaign budget is insufficient");
        }

        BigDecimal remaining = available.subtract(amount);

        boolean exhausted = percentage ? remaining.signum() == 0 : remaining.compareTo(amount) < 0;

        return new BudgetReservation(terms.campaignId(), amount, remaining, exhausted);
    }
}
