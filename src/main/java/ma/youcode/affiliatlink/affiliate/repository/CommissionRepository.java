package ma.youcode.affiliatlink.affiliate.repository;

import jakarta.persistence.LockModeType;

import ma.youcode.affiliatlink.affiliate.entity.Commission;
import ma.youcode.affiliatlink.affiliate.entity.CommissionStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface CommissionRepository extends JpaRepository<Commission, Long> {

    @Query(
            """
            select coalesce(sum(c.amount), 0)
            from Commission c
            where c.click.participation.campaignId = :campaignId
              and c.status <> :excludedStatus
            """)
    BigDecimal sumCommittedAmount(
            @Param("campaignId") Long campaignId,
            @Param("excludedStatus") CommissionStatus excludedStatus);

    @Query(
            """
            select c.click.participation.campaignId
            from Commission c
            where c.id = :commissionId
            """)
    Optional<Long> findCampaignIdByCommissionId(@Param("commissionId") Long commissionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Commission c where c.id = :commissionId")
    Optional<Commission> findByIdForDecision(@Param("commissionId") Long commissionId);

    @Query(
            value =
                    """
                    select c from Commission c
                    join fetch c.click cl join fetch cl.participation p
                    left join fetch c.conversion
                    where p.publisherId = :publisherId and (:status is null or c.status = :status)
                    """,
            countQuery =
                    """
select count(c) from Commission c where c.click.participation.publisherId = :publisherId
  and (:status is null or c.status = :status)
""")
    Page<Commission> findPublisherHistory(
            @Param("publisherId") Long publisherId,
            @Param("status") CommissionStatus status,
            Pageable pageable);

    @Query(
            value =
                    """
                    select c from Commission c
                    join fetch c.click cl join fetch cl.participation p
                    left join fetch c.conversion
                    where p.campaignId = :campaignId and (:status is null or c.status = :status)
                    """,
            countQuery =
                    """
select count(c) from Commission c where c.click.participation.campaignId = :campaignId
  and (:status is null or c.status = :status)
""")
    Page<Commission> findCampaignHistory(
            @Param("campaignId") Long campaignId,
            @Param("status") CommissionStatus status,
            Pageable pageable);
}
