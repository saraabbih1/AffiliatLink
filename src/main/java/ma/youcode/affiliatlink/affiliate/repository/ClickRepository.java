package ma.youcode.affiliatlink.affiliate.repository;

import ma.youcode.affiliatlink.affiliate.entity.Click;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface ClickRepository extends JpaRepository<Click, UUID> {

    boolean existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
            Long participationId, String ipHash, Instant cutoff);
}
