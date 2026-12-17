package ma.youcode.affiliatlink.affiliate.repository;

import jakarta.persistence.LockModeType;

import ma.youcode.affiliatlink.affiliate.entity.Participation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ParticipationRepository extends JpaRepository<Participation, Long> {

    boolean existsByPublisherIdAndCampaignId(Long publisherId, Long campaignId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participation p where p.code = :code")
    Optional<Participation> findByCodeForTracking(@Param("code") String code);

    @Query("select p.campaignId from Participation p where p.code = :code and p.active = true")
    Optional<Long> findCampaignIdByCode(@Param("code") String code);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "update Participation p set p.active = false where p.campaignId = :campaignId and"
                + " p.active = true")
    int deactivateByCampaignId(@Param("campaignId") Long campaignId);
}
