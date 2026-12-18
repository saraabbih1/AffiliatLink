package ma.youcode.affiliatlink.affiliate.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The combined PATCH contract shown in the official sequence diagram. */
public record CommissionDecisionRequest(@NotNull Decision decision, @Size(max = 500) String motif) {
    public enum Decision {
        VALIDER,
        REFUSER
    }
}
