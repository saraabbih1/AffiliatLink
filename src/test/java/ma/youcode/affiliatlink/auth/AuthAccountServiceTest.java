package ma.youcode.affiliatlink.auth;

import java.util.UUID;
import ma.youcode.affiliatlink.auth.config.PasswordConfig;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthAccountServiceTest {
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"PUBLISHER", "ADVERTISER"})
    void registrationHashesPasswordAndBindsTheRouteRoleAndProfile(Role role) {
        var repository = mock(AuthAccountRepository.class);
        var encoder = new PasswordConfig().passwordEncoder();
        var service = new AuthAccountService(repository, encoder);
        String password = UUID.randomUUID().toString();
        if (role == Role.PUBLISHER) service.createPublisherAccount(88L, "unit@example.test", password);
        else service.createAdvertiserAccount(88L, "unit@example.test", password);
        var captured = ArgumentCaptor.forClass(AuthAccount.class);
        verify(repository).save(captured.capture());
        var account = captured.getValue();
        assertThat(account.getRole()).isEqualTo(role);
        assertThat(account.getProfileId()).isEqualTo(88L);
        assertThat(account.isEnabled()).isTrue();
        assertThat(account.getPasswordHash().equals(password)).isFalse();
        assertThat(encoder.matches(password, account.getPasswordHash())).isTrue();
    }

    @Test
    void encoderFailureDoesNotPersistAnAccount() {
        var repository = mock(AuthAccountRepository.class);
        var encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenThrow(new IllegalStateException("Hashing unavailable"));
        var service = new AuthAccountService(repository, encoder);
        assertThatThrownBy(() -> service.createAdvertiserAccount(88L, "unit@example.test", UUID.randomUUID().toString()))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void persistenceFailureIsPropagatedToTheRegistrationTransaction() {
        var repository = mock(AuthAccountRepository.class);
        var encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn(UUID.randomUUID().toString());
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("Duplicate account"));
        var service = new AuthAccountService(repository, encoder);
        assertThatThrownBy(() -> service.createPublisherAccount(88L, "unit@example.test", UUID.randomUUID().toString()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
