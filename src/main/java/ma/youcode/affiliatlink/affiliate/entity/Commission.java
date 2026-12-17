package ma.youcode.affiliatlink.affiliate.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import ma.youcode.affiliatlink.common.BusinessRuleException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "affiliate_commissions")
public class Commission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "click_id", nullable = false, updatable = false)
    private Click click;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversion_id", unique = true, updatable = false)
    private Conversion conversion;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CommissionStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Commission() {}

    private Commission(Click click, Conversion conversion, BigDecimal amount, Instant createdAt) {
        this.click = Objects.requireNonNull(click, "Click is required");
        this.conversion = conversion;

        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Commission amount must not be negative");
        }

        this.amount = amount.setScale(2, RoundingMode.UNNECESSARY);
        this.status = CommissionStatus.EN_ATTENTE;
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
    }

    public static Commission forClick(Click click, BigDecimal amount, Instant createdAt) {
        Objects.requireNonNull(click, "Click is required");

        if (!click.isBillable()) {
            throw new IllegalArgumentException("A CPC commission requires a billable click");
        }

        return new Commission(click, null, amount, createdAt);
    }

    public static Commission forConversion(
            Conversion conversion, BigDecimal amount, Instant createdAt) {
        Objects.requireNonNull(conversion, "Conversion is required");

        return new Commission(conversion.getClick(), conversion, amount, createdAt);
    }

    public void approve(Instant decisionTime) {
        requirePending();

        this.decidedAt = Objects.requireNonNull(decisionTime, "Decision time is required");
        this.status = CommissionStatus.VALIDEE;
    }

    public void reject(String reason, Instant decisionTime) {
        requirePending();

        if (reason == null || reason.isBlank() || reason.strip().length() > 500) {
            throw new IllegalArgumentException(
                    "A rejection reason of at most 500 characters is required");
        }

        Instant moment = Objects.requireNonNull(decisionTime, "Decision time is required");

        this.rejectionReason = reason.strip();
        this.decidedAt = moment;
        this.status = CommissionStatus.REFUSEE;
    }

    private void requirePending() {
        if (status != CommissionStatus.EN_ATTENTE) {
            throw new BusinessRuleException("A decided commission cannot change status");
        }
    }

    public Long getId() {
        return id;
    }

    public Click getClick() {
        return click;
    }

    public Conversion getConversion() {
        return conversion;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CommissionStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
