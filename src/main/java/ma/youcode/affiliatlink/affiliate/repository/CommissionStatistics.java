package ma.youcode.affiliatlink.affiliate.repository;

import ma.youcode.affiliatlink.affiliate.entity.CommissionStatus;

import java.math.BigDecimal;

public interface CommissionStatistics {

    Long getGroupId();

    CommissionStatus getStatus();

    BigDecimal getTotalAmount();
}
