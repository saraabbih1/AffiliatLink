package ma.youcode.affiliatlink.affiliate;

import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.listener.CampaignStoppedListener;
import ma.youcode.affiliatlink.affiliate.repository.ParticipationRepository;
import ma.youcode.affiliatlink.common.BudgetEpuise;
import ma.youcode.affiliatlink.offer.CampaignStopped;
import ma.youcode.affiliatlink.offer.listener.BudgetExhaustedListener;
import ma.youcode.affiliatlink.offer.service.CampaignService;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

class ModuleListenersTest {
    @Test
    void budgetListenerDelegatesOnlyThroughItsOwnModuleService() {
        // Arrange
        var service = mock(CampaignService.class);
        var listener = new BudgetExhaustedListener(service);
        // Act
        listener.on(new BudgetEpuise(4L, new BigDecimal("200"), Instant.now()));
        // Assert
        verify(service).pauseForExhaustedBudget(4L);
    }

    @Test
    void repeatedStopEventsAreIdempotentUpdatesWithoutDeletingHistory() {
        // Arrange
        var repository = mock(ParticipationRepository.class);
        var listener = new CampaignStoppedListener(repository);
        var event = new CampaignStopped(4L, "PAUSED", Instant.now());
        // Act
        listener.on(event);
        listener.on(event);
        // Assert
        verify(repository, times(2)).deactivateByCampaignId(4L);
        verifyNoMoreInteractions(repository);
    }
}
