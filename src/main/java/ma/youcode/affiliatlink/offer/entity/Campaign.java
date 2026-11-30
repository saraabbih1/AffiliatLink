
package ma.youcode.affiliatlink.offer.entity;

import ma.youcode.affiliatlink.common.InvalidRequestException;

import java.util.Objects;
import ma.youcode.affiliatlink.common.InvalidStatusTransitionException;
import ma.youcode.affiliatlink.common.BusinessRuleException;

import jakarta.persistence.*;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.offer.entity.enums.PayoutModel;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "offer_campaigns")
public class Campaign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal budget;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayoutModel payoutModel;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal payoutValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CampaignStatus status = CampaignStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offer_id", nullable = false)
    private Offer offer;

    protected Campaign() {
    }

    public Campaign(
            String name,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal budget,
            PayoutModel payoutModel,
            BigDecimal payoutValue,
            Long offerId
    ) {
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
        this.budget = budget;
        this.payoutModel = payoutModel;
        this.payoutValue = payoutValue;
        this.offer = offerId == null ? null : Offer.reference(offerId);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public void setBudget(BigDecimal budget) {
        this.budget = budget;
    }

    public PayoutModel getPayoutModel() {
        return payoutModel;
    }

    public void setPayoutModel(PayoutModel payoutModel) {
        this.payoutModel = payoutModel;
    }

    public BigDecimal getPayoutValue() {
        return payoutValue;
    }

    public void setPayoutValue(BigDecimal payoutValue) {
        this.payoutValue = payoutValue;
    }

    public CampaignStatus getStatus() {
        return status;
    }

    public void setStatus(CampaignStatus status) {
        changeStatus(status);
    }

    public Long getOfferId() {
        return offer == null ? null : offer.getId();
    }

    public void setOfferId(Long offerId) {
        setOffer(Offer.reference(offerId));
    }

    public Offer getOffer() {
        return offer;
    }

    public void setOffer(Offer offer) {
        Objects.requireNonNull(offer, "Offer is required");
        if (this.offer == offer) return;
        if (this.offer != null) this.offer.getCampaigns().remove(this);
        this.offer = offer;
        if (!offer.getCampaigns().contains(this)) offer.getCampaigns().add(this);
    }

    public void changeStatus(CampaignStatus next) {
        changeStatus(next, LocalDate.now());
    }

    public void changeStatus(CampaignStatus next, LocalDate today) {
        validateStatusChange(next, today);
        status = next;
    }

    public void validateStatusChange(CampaignStatus next, LocalDate today) {
        if (next == null) {
            throw new InvalidRequestException("status", "New status is required");
        }
        boolean allowed = switch (status) {
            case DRAFT -> next == CampaignStatus.ACTIVE;
            case ACTIVE -> next == CampaignStatus.PAUSED || next == CampaignStatus.ENDED;
            case PAUSED -> next == CampaignStatus.ACTIVE || next == CampaignStatus.ENDED;
            case ENDED -> false;
        };
        if (!allowed) {
            throw new InvalidStatusTransitionException(
                    "Invalid campaign status transition from " + status + " to " + next);
        }
        if (next == CampaignStatus.ACTIVE && endDate.isBefore(today)) {
            throw new BusinessRuleException(
                    "Cannot activate an expired campaign");
        }
    }
}
