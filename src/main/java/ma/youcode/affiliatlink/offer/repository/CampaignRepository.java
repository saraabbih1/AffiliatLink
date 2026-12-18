package ma.youcode.affiliatlink.offer.repository;

import jakarta.persistence.LockModeType;

import ma.youcode.affiliatlink.offer.entity.Campaign;
import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CampaignRepository extends JpaRepository<Campaign, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Campaign c where c.id = :id")
    Optional<Campaign> findByIdForBudgetUpdate(Long id);

    Page<Campaign> findByOffer_AdvertiserId(Long advertiserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "select c from Campaign c where c.offer.id = :offerId and c.status = :status order by"
                    + " c.id")
    List<Campaign> findByOfferIdAndStatus(Long offerId, CampaignStatus status);

    List<Campaign> findByStatus(CampaignStatus status);

    @Query("select c.offer.id from Campaign c where c.id = :id")
    Optional<Long> findOfferIdById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "select c from Campaign c where c.offer.id = :offerId and c.status = :status and c.id"
                    + " <> :campaignId order by c.id")
    List<Campaign> findByOfferIdAndStatusExcluding(
            Long offerId, CampaignStatus status, Long campaignId);
}
