package ma.youcode.affiliatlink.auth.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.entity.RefreshSession;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import ma.youcode.affiliatlink.auth.repository.RefreshSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;
import static ma.youcode.affiliatlink.support.JwtTestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtSessionValidatorTest {
    final RefreshSessionRepository sessions = mock(RefreshSessionRepository.class);
    final AuthAccountRepository accounts = mock(AuthAccountRepository.class);
    final LoginService login = mock(LoginService.class);
    final PendingPublisherParticipationAccess pendingParticipation = mock(PendingPublisherParticipationAccess.class);
    final JwtSessionValidator validator = new JwtSessionValidator(sessions, accounts, login, pendingParticipation);

    @Test void matchingUsableSessionAccountRoleAndProfileAreAccepted() {
        usableSession();
        var account = account();
        when(login.canLogIn(account)).thenReturn(true);
        assertThat(validator.validate(jwt("valid")).hasErrors()).isFalse();
    }

    @ParameterizedTest @ValueSource(strings = {"subject", "sid", "missingSid"})
    void malformedIdentityIsRefusedWithoutDatabaseLookup(String scenario) {
        assertThat(validator.validate(jwt(scenario)).hasErrors()).isTrue();
        verifyNoInteractions(sessions, accounts, login);
    }

    @ParameterizedTest @ValueSource(strings = {"missing", "expired", "revoked", "otherAccount"})
    void unusableOrForeignSessionIsRefusedBeforeAccountLookup(String scenario) {
        var session = new RefreshSession("otherAccount".equals(scenario) ? 99L : 42L,
                UUID.randomUUID().toString(), Instant.now().plusSeconds("expired".equals(scenario) ? -1 : 300));
        if ("revoked".equals(scenario)) session.revoke(Instant.now());
        when(sessions.findById(11L)).thenReturn("missing".equals(scenario) ? Optional.empty() : Optional.of(session));
        assertThat(validator.validate(jwt("valid")).hasErrors()).isTrue();
        verifyNoInteractions(accounts, login);
    }

    @Test void missingAccountIsRefused() {
        usableSession();
        when(accounts.findById(42L)).thenReturn(Optional.empty());
        assertThat(validator.validate(jwt("valid")).hasErrors()).isTrue();
        verifyNoInteractions(login);
    }

    @Test void inactiveAccountIsRefused() {
        usableSession();
        var account = account();
        when(login.canLogIn(account)).thenReturn(false);
        assertThat(validator.validate(jwt("valid")).hasErrors()).isTrue();
    }

    @ParameterizedTest @ValueSource(strings = {"role", "profile"})
    void changedRoleOrProfileCannotReuseOldIdentityClaims(String scenario) {
        usableSession();
        var account = account();
        when(login.canLogIn(account)).thenReturn(true);
        assertThat(validator.validate(jwt(scenario)).hasErrors()).isTrue();
    }

    private void usableSession() {
        when(sessions.findById(11L)).thenReturn(Optional.of(new RefreshSession(42L, UUID.randomUUID().toString(), Instant.now().plusSeconds(300))));
    }
    private AuthAccount account() {
        var account = new AuthAccount("unit@example.test", UUID.randomUUID().toString(), Role.ADVERTISER, 88L);
        when(accounts.findById(42L)).thenReturn(Optional.of(account));
        return account;
    }
    private Jwt jwt(String scenario) {
        var claims = claims();
        switch (scenario) {
            case "subject" -> claims.put("sub", "invalid");
            case "sid" -> claims.put("sid", "invalid");
            case "missingSid" -> claims.remove("sid");
            case "role" -> claims.put("role", "ADMIN");
            case "profile" -> claims.put("profileId", 99L);
            default -> { }
        }
        return Jwt.withTokenValue(UUID.randomUUID().toString()).header("alg", "HS256").claims(c -> c.putAll(claims)).build();
    }
}
