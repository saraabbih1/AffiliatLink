package ma.youcode.affiliatlink.affiliate.repository;

import ma.youcode.affiliatlink.affiliate.entity.Participation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@Transactional(readOnly = true)
public interface PerformanceRepository extends Repository<Participation, Long> {

    Page<Participation> findByPublisherId(Long publisherId, Pageable pageable);

    @Query(
            """
            select c.participation.id as groupId,
                   count(c) as totalClicks,
                   sum(case when c.billable = true then 1 else 0 end)
                       as billableClicks
            from Click c
            where c.participation.id in (:participationIds)
            group by c.participation.id
            """)
    List<ClickStatistics> clicksByParticipationIds(
            @Param("participationIds") Collection<Long> participationIds);

    @Query(
            """
            select c.participation.campaignId as groupId,
                   count(c) as totalClicks,
                   sum(case when c.billable = true then 1 else 0 end)
                       as billableClicks
            from Click c
            where c.participation.campaignId in (:campaignIds)
            group by c.participation.campaignId
            """)
    List<ClickStatistics> clicksByCampaignIds(@Param("campaignIds") Collection<Long> campaignIds);

    @Query(
            """
            select cv.click.participation.id as groupId,
                   count(cv) as conversions
            from Conversion cv
            where cv.click.participation.id in (:participationIds)
            group by cv.click.participation.id
            """)
    List<ConversionStatistics> conversionsByParticipationIds(
            @Param("participationIds") Collection<Long> participationIds);

    @Query(
            """
            select cv.click.participation.campaignId as groupId,
                   count(cv) as conversions
            from Conversion cv
            where cv.click.participation.campaignId in (:campaignIds)
            group by cv.click.participation.campaignId
            """)
    List<ConversionStatistics> conversionsByCampaignIds(
            @Param("campaignIds") Collection<Long> campaignIds);

    @Query(
            """
            select c.click.participation.id as groupId,
                   c.status as status,
                   sum(c.amount) as totalAmount
            from Commission c
            where c.click.participation.id in (:participationIds)
            group by c.click.participation.id, c.status
            """)
    List<CommissionStatistics> commissionsByParticipationIds(
            @Param("participationIds") Collection<Long> participationIds);

    @Query(
            """
            select c.click.participation.campaignId as groupId,
                   c.status as status,
                   sum(c.amount) as totalAmount
            from Commission c
            where c.click.participation.campaignId in (:campaignIds)
            group by c.click.participation.campaignId, c.status
            """)
    List<CommissionStatistics> commissionsByCampaignIds(
            @Param("campaignIds") Collection<Long> campaignIds);
}
