package ma.youcode.affiliatlink.auth.service;

import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.entity.RefreshSession;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.auth.exception.InvalidRefreshTokenException;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import ma.youcode.affiliatlink.auth.repository.RefreshSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import static ma.youcode.affiliatlink.support.JwtTestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RefreshTokenServiceTest {
    final RefreshSessionRepository sessions = mock(RefreshSessionRepository.class);
    final AuthAccountRepository accounts = mock(AuthAccountRepository.class);
    final LoginService login = mock(LoginService.class);
    final AccessTokenService access = mock(AccessTokenService.class);
    final RefreshTokenService service = new RefreshTokenService(sessions, accounts, login, access);

    @Test void refreshGenerationPersistsOnlyDigestWithSevenDayExpiration() throws Exception {
        var saved = mock(RefreshSession.class);
        when(saved.getId()).thenReturn(11L);
        when(sessions.save(any())).thenReturn(saved);
        var issued = service.createRefreshToken(42L);
        var captured = ArgumentCaptor.forClass(RefreshSession.class);
        verify(sessions).save(captured.capture());
        assertThat(issued.sessionId()).isEqualTo(11L);
        assertThat(issued.token().length()).isEqualTo(43);
        assertThat(Base64.getUrlDecoder().decode(issued.token()).length).isEqualTo(32);
        Object storedDigest = ReflectionTestUtils.getField(captured.getValue(), "tokenHash");
        assertThat(digest(issued.token()).equals(storedDigest)).isTrue();
        assertThat(issued.token().equals(storedDigest)).isFalse();
        assertThat(captured.getValue().isUsableAt(Instant.now().plus(6, ChronoUnit.DAYS))).isTrue();
        assertThat(captured.getValue().isUsableAt(Instant.now().plus(8, ChronoUnit.DAYS))).isFalse();
    }

    @ParameterizedTest @ValueSource(strings = {"empty", "short", "invalid"})
    void malformedProofIsRejectedBeforeDatabaseLookup(String scenario) {
        String proof = switch (scenario) { case "empty" -> ""; case "short" -> UUID.randomUUID().toString(); default -> "!".repeat(43); };
        assertThatThrownBy(() -> service.refresh(proof)).isInstanceOf(InvalidRefreshTokenException.class);
        verifyNoInteractions(sessions, accounts, login, access);
    }

    @ParameterizedTest @ValueSource(strings = {"missing", "expired", "revoked"})
    void unknownExpiredOrRevokedRefreshIsRejected(String scenario) throws Exception {
        String proof = proof();
        var session = new RefreshSession(42L, digest(proof), Instant.now().plusSeconds("expired".equals(scenario) ? -1 : 300));
        if ("revoked".equals(scenario)) session.revoke(Instant.now());
        when(sessions.findByTokenHash(digest(proof))).thenReturn("missing".equals(scenario) ? Optional.empty() : Optional.of(session));
        assertThatThrownBy(() -> service.refresh(proof)).isInstanceOf(InvalidRefreshTokenException.class);
        verifyNoInteractions(accounts, login, access);
        verify(sessions, never()).save(any());
    }

    @Test void inactiveAccountDoesNotConsumeRefreshOrIssueTokens() throws Exception {
        String proof = proof();
        var session = session(proof);
        var account = account();
        when(login.canLogIn(account)).thenReturn(false);
        assertThatThrownBy(() -> service.refresh(proof)).isInstanceOf(InvalidRefreshTokenException.class);
        assertThat(session.isUsableAt(Instant.now())).isTrue();
        verifyNoInteractions(access);
        verify(sessions, never()).save(any());
    }

    @Test void rotationRevokesOldRowAndUsesReplacementSessionForNewAccess() throws Exception {
        String proof = proof();
        var previous = session(proof);
        var account = account();
        when(login.canLogIn(account)).thenReturn(true);
        var replacement = mock(RefreshSession.class);
        when(replacement.getId()).thenReturn(22L);
        when(sessions.save(any())).thenReturn(replacement);
        String generatedAccess = UUID.randomUUID().toString();
        when(access.createAccessToken(account, 22L)).thenReturn(generatedAccess);
        var response = service.refresh(proof);
        assertThat(previous.isUsableAt(Instant.now())).isFalse();
        assertThat(response.accessToken().equals(generatedAccess)).isTrue();
        assertThat(response.refreshToken().equals(proof)).isFalse();
        verify(access).createAccessToken(account, 22L);
    }

    @Test void logoutRevokesKnownProofAndRepeatingItIsIdempotent() throws Exception {
        String proof = proof();
        var session = session(proof);
        service.logout(proof);
        service.logout(proof);
        assertThat(session.isUsableAt(Instant.now())).isFalse();
        verifyNoInteractions(accounts, login, access);
    }

    private RefreshSession session(String proof) throws Exception {
        var session = new RefreshSession(42L, digest(proof), Instant.now().plusSeconds(300));
        when(sessions.findByTokenHash(digest(proof))).thenReturn(Optional.of(session));
        return session;
    }
    private AuthAccount account() {
        var account = new AuthAccount("unit@example.test", UUID.randomUUID().toString(), Role.ADMIN, null);
        ReflectionTestUtils.setField(account, "id", 42L);
        when(accounts.findById(42L)).thenReturn(Optional.of(account));
        return account;
    }
    private String proof() { return Base64.getUrlEncoder().withoutPadding().encodeToString(key(32)); }
    private String digest(String proof) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Base64.getUrlDecoder().decode(proof)));
    }
}
