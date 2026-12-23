package ma.youcode.affiliatlink.common;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.assertj.core.api.Assertions.*;

class BusinessMetricsTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final BusinessMetrics metrics = new BusinessMetrics(registry);

    @AfterEach void cleanup() {
        TransactionSynchronizationManager.clear();
        registry.close();
    }

    @Test void recordsOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        metrics.click(true);
        metrics.commission("CPA");
        metrics.decision(true);
        metrics.pauses("budget_epuise", 2);
        assertThat(registry.getMeters()).isEmpty();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(registry.get("affiliate.clics").tag("facturable", "true").counter().count()).isEqualTo(1);
        assertThat(registry.get("affiliate.commissions").tag("modele", "CPA").counter().count()).isEqualTo(1);
        assertThat(registry.get("affiliate.commissions.decisions").tag("decision", "validee").counter().count()).isEqualTo(1);
        assertThat(registry.get("affiliate.campagnes.pauses").tag("cause", "budget_epuise").counter().count()).isEqualTo(2);
    }

    @Test void rollbackDoesNotCount() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        metrics.click(false);
        metrics.commission("CPL");
        metrics.decision(false);
        metrics.pauses("advertiser_suspendu", 3);
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertThat(registry.getMeters()).isEmpty();
    }

    @Test void emptyReplayDoesNotCountAndTagsAreBounded() {
        metrics.pauses("advertiser_suspendu", 0);
        assertThat(registry.getMeters()).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> metrics.commission("user-42"));
        assertThatIllegalArgumentException().isThrownBy(() -> metrics.pauses("campaign-42", 1));
    }
}
