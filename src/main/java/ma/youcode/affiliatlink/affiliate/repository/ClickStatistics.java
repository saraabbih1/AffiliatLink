package ma.youcode.affiliatlink.affiliate.repository;

public interface ClickStatistics {

    Long getGroupId();

    long getTotalClicks();

    long getBillableClicks();
}
