package ma.youcode.affiliatlink.offer.repository;

import java.util.Optional;

import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.offer.entity.Campaign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CampaignRepository extends JpaRepository<Campaign, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Campaign c where c.id = :id")
    Optional<Campaign> findByIdForBudgetUpdate(Long id);

    org.springframework.data.domain.Page<Campaign> findByOffer_AdvertiserId(
            Long advertiserId, org.springframework.data.domain.Pageable pageable);

    @Query("select c from Campaign c where c.offer.id = :offerId and c.status = :status")
    List<Campaign> findByOfferIdAndStatus(
            Long offerId,
            CampaignStatus status
    );
    List<Campaign> findByStatus(CampaignStatus status);

    @Query("select c.offer.id from Campaign c where c.id = :id")
    Optional<Long> findOfferIdById(Long id);

    @Query("select c from Campaign c where c.offer.id = :offerId and c.status = :status and c.id <> :campaignId")
    List<Campaign> findByOfferIdAndStatusExcluding(Long offerId, CampaignStatus status, Long campaignId);
}
