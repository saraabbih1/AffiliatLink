package ma.youcode.affiliatlink.auth.service;

import java.util.Optional;
import java.util.UUID;
import ma.youcode.affiliatlink.auth.LoginProfileStatus;
import ma.youcode.affiliatlink.auth.dto.LoginRequest;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.auth.exception.InvalidLoginException;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoginServiceTest {
    final AuthAccountRepository repository = mock(AuthAccountRepository.class);
    final PasswordEncoder encoder = mock(PasswordEncoder.class);
    final LoginProfileStatus profiles = mock(LoginProfileStatus.class);
    final String password = UUID.randomUUID().toString();
    final String digest = UUID.randomUUID().toString();
    final String dummy = UUID.randomUUID().toString();
    LoginService service;

    @BeforeEach void setup() {
        when(encoder.encode(anyString())).thenReturn(dummy);
        service = new LoginService(repository, encoder, profiles);
    }

    @ParameterizedTest @EnumSource(value = Role.class, names = {"PUBLISHER", "ADVERTISER"})
    void correctCredentialsAndActiveProfileAuthenticate(Role role) {
        var account = stored(role, 88L);
        when(profiles.isActive(88L)).thenReturn(true);
        assertThat(service.authenticate(request())).isSameAs(account);
    }

    @Test void enabledAdminCanAuthenticateWithoutCommercialProfile() {
        var account = stored(Role.ADMIN, null);
        assertThat(service.authenticate(request())).isSameAs(account);
        verifyNoInteractions(profiles);
    }

    @ParameterizedTest @EnumSource(value = Role.class, names = {"PUBLISHER", "ADVERTISER"})
    void suspendedPublisherOrPendingAdvertiserCannotAuthenticate(Role role) {
        stored(role, 88L);
        when(profiles.isActive(88L)).thenReturn(false);
        refused();
    }

    @Test void pendingPublisherCanLogInWithoutGeneralOrRefreshEligibility() {
        // Arrange
        var account = stored(Role.PUBLISHER, 88L);
        when(profiles.isActive(88L)).thenReturn(false);
        when(profiles.isPendingPublisher(88L)).thenReturn(true);
        // Act / Assert
        assertThat(service.authenticate(request())).isSameAs(account);
        assertThat(service.canLogIn(account)).isFalse();
        assertThat(service.isPendingPublisher(account)).isTrue();
    }

    @Test void disabledAccountIsRefusedBeforeProfileLookup() {
        var account = stored(Role.ADVERTISER, 88L);
        ReflectionTestUtils.setField(account, "enabled", false);
        refused();
        verifyNoInteractions(profiles);
    }

    @Test void commercialAccountWithoutProfileIsRefused() {
        stored(Role.ADVERTISER, null);
        refused();
        verifyNoInteractions(profiles);
    }

    @Test void wrongPasswordIsRefusedWithoutCheckingProfile() {
        stored(Role.ADVERTISER, 88L);
        when(encoder.matches(password, digest)).thenReturn(false);
        refused();
        verifyNoInteractions(profiles);
    }

    @Test void unknownAccountUsesDummyHashAndSameGenericRefusal() {
        when(repository.findByLoginEmail("unit@example.test")).thenReturn(Optional.empty());
        refused();
        verify(encoder).matches(password, dummy);
        verifyNoInteractions(profiles);
    }

    private AuthAccount stored(Role role, Long profileId) {
        var account = new AuthAccount("unit@example.test", digest, role, profileId);
        when(repository.findByLoginEmail("unit@example.test")).thenReturn(Optional.of(account));
        when(encoder.matches(password, digest)).thenReturn(true);
        return account;
    }
    private LoginRequest request() { return new LoginRequest("unit@example.test", password); }
    private void refused() {
        assertThatThrownBy(() -> service.authenticate(request())).isInstanceOf(InvalidLoginException.class)
                .hasMessage("Invalid login credentials");
    }
}
