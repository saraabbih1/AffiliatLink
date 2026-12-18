package ma.youcode.affiliatlink.affiliate.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "affiliate_clicks")
public class Click {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participation_id", nullable = false, updatable = false)
    private Participation participation;

    @Column(name = "ip_hash", nullable = false, length = 64, updatable = false)
    private String ipHash;

    @Column(nullable = false, updatable = false)
    private boolean billable;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Click() {}

    public Click(Participation participation, String ipHash, boolean billable, Instant createdAt) {
        this.participation = Objects.requireNonNull(participation, "Participation is required");

        if (ipHash == null || !ipHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException(
                    "IP hash must contain 64 lowercase hexadecimal characters");
        }

        this.ipHash = ipHash;
        this.billable = billable;
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
    }

    public UUID getId() {
        return id;
    }

    public Participation getParticipation() {
        return participation;
    }

    public String getIpHash() {
        return ipHash;
    }

    public boolean isBillable() {
        return billable;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
