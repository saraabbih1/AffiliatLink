package ma.youcode.affiliatlink.affiliate.repository;

import ma.youcode.affiliatlink.affiliate.entity.Conversion;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface ConversionRepository extends JpaRepository<Conversion, Long> {

    @Transactional(readOnly = true)
    @EntityGraph(attributePaths = "click")
    Optional<Conversion> findByAdvertiserIdAndOrderId(Long advertiserId, String orderId);
}
