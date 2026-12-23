package ma.youcode.affiliatlink.common;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Counts committed state changes, never attempts rolled back by the transaction manager. */
@Component
public class BusinessMetrics {
    private final MeterRegistry registry;

    public BusinessMetrics(MeterRegistry registry) { this.registry = registry; }

    public void click(boolean billable) {
        committed(() -> registry.counter("affiliate.clics", "facturable", Boolean.toString(billable)).increment());
    }
    public void commission(String model) {
        if (!java.util.Set.of("CPC", "CPL", "CPA").contains(model)) throw new IllegalArgumentException("Unknown model");
        committed(() -> registry.counter("affiliate.commissions", "modele", model).increment());
    }
    public void decision(boolean approved) {
        committed(() -> registry.counter("affiliate.commissions.decisions", "decision", approved ? "validee" : "refusee").increment());
    }
    public void pauses(String cause, int count) {
        if (!java.util.Set.of("budget_epuise", "advertiser_suspendu").contains(cause)) throw new IllegalArgumentException("Unknown cause");
        if (count > 0) committed(() -> registry.counter("affiliate.campagnes.pauses", "cause", cause).increment(count));
    }
    private void committed(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) throw new IllegalStateException("Transaction synchronization required");
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run();
        }
    }
}

