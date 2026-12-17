package ma.youcode.affiliatlink.affiliate.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "affiliate_participations",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_affiliate_participations_publisher_campaign",
                    columnNames = {"publisher_id", "campaign_id"}),
            @UniqueConstraint(name = "uk_affiliate_participations_code", columnNames = "code")
        })
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "publisher_id", nullable = false, updatable = false)
    private Long publisherId;

    @Column(name = "campaign_id", nullable = false, updatable = false)
    private Long campaignId;

    @Column(nullable = false, unique = true, length = 36, updatable = false)
    private String code;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Participation() {}

    public Participation(Long publisherId, Long campaignId) {
        if (publisherId == null || publisherId <= 0 || campaignId == null || campaignId <= 0) {
            throw new IllegalArgumentException("Publisher and campaign ids must be positive");
        }

        this.publisherId = publisherId;
        this.campaignId = campaignId;
        this.code = UUID.randomUUID().toString();
        this.active = true;
        this.createdAt = Instant.now();
    }

    public void deactivate() {
        this.active = false;
    }

    public Long getId() {
        return id;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public String getCode() {
        return code;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
