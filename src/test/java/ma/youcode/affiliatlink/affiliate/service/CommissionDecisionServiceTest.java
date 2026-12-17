package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.dto.RejectCommissionRequest;
import ma.youcode.affiliatlink.affiliate.entity.*;
import ma.youcode.affiliatlink.affiliate.mapper.CommissionMapper;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.offer.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class CommissionDecisionServiceTest {
    @Mock CommissionRepository repository;
    @Mock CurrentActor user;
    @Mock CampaignApi api;

    private CommissionDecisionService service() {
        return new CommissionDecisionService(
                repository, user, api, Mappers.getMapper(CommissionMapper.class), CLOCK);
    }

    private Commission owned() {
        Commission c = commission();
        when(user.requireAdvertiserProfileId()).thenReturn(15L);
        when(repository.findCampaignIdByCommissionId(1L)).thenReturn(Optional.of(4L));
        when(api.getConversionPolicy(4L))
                .thenReturn(new CampaignConversionPolicy(4L, 15L, false, true));
        when(repository.findByIdForDecision(1L)).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void unknownCommissionReturns404() {
        when(user.requireAdvertiserProfileId()).thenReturn(15L);
        assertThatThrownBy(() -> service().approve(99L))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(api);
    }

    @Test
    void anotherAdvertiserIsDeniedBeforeAcquiringDecisionLock() {
        when(user.requireAdvertiserProfileId()).thenReturn(99L);
        when(repository.findCampaignIdByCommissionId(1L)).thenReturn(Optional.of(4L));
        when(api.getConversionPolicy(4L))
                .thenReturn(new CampaignConversionPolicy(4L, 15L, false, true));
        assertThatThrownBy(() -> service().reject(1L, new RejectCommissionRequest("annulée")))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(repository, never()).findByIdForDecision(anyLong());
    }

    @Test
    void locksCampaignBeforeCommissionAndApproves() {
        owned();
        var r = service().approve(1L);
        assertThat(r.status()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(r.decidedAt()).isEqualTo(NOW);
        var order = inOrder(api, repository);
        order.verify(api).getPayoutTermsForUpdate(4L);
        order.verify(repository).findByIdForDecision(1L);
        order.verify(repository).flush();
    }

    @Test
    void refusalPreservesAmountAndStoresReason() {
        owned();
        var r = service().reject(1L, new RejectCommissionRequest(" commande annulée "));
        assertThat(r.status()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(r.rejectionReason()).isEqualTo("commande annulée");
        assertThat(r.amount()).isEqualByComparingTo("50");
    }

    @Test
    void alreadyDecidedCommissionReturns409() {
        Commission c = owned();
        c.reject("annulée", NOW);
        assertThatThrownBy(() -> service().approve(1L)).isInstanceOf(BusinessRuleException.class);
        verify(repository, never()).flush();
    }
}
