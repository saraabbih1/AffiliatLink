package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.entity.ConversionType;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.ConversionRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.CurrentActor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class ConversionServiceTest {
    @Mock CurrentActor user;
    @Mock ConversionRegistrationService registration;
    @Mock ConversionRepository repository;

    private ConversionService service() {
        return new ConversionService(
                user, registration, repository, Mappers.getMapper(ConversionMapper.class));
    }

    @Test
    void concurrentDuplicateReturnsExistingConversion() {
        var c = conversion();
        var r = new PostbackRequest(c.getClick().getId(), " CMD-1001 ", ConversionType.SALE, null);
        when(user.requireAdvertiserProfileId()).thenReturn(15L);
        when(registration.register(15L, "CMD-1001", r))
                .thenThrow(new DataIntegrityViolationException("unique"));
        when(repository.findByAdvertiserIdAndOrderId(15L, "CMD-1001")).thenReturn(Optional.of(c));
        assertThat(service().register(r).created()).isFalse();
    }

    @Test
    void realBudgetConflictIsNotTurnedIntoSuccess() {
        var r = new PostbackRequest(click(true).getId(), "CMD-1001", ConversionType.SALE, null);
        when(user.requireAdvertiserProfileId()).thenReturn(15L);
        when(registration.register(15L, "CMD-1001", r))
                .thenThrow(new BusinessRuleException("budget"));
        assertThatThrownBy(() -> service().register(r))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("budget");
    }
}
