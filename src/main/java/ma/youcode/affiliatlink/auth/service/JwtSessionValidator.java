package ma.youcode.affiliatlink.auth.service;

import java.time.Instant;
import java.util.Objects;

import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import ma.youcode.affiliatlink.auth.repository.RefreshSessionRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class JwtSessionValidator implements OAuth2TokenValidator<Jwt> {

    private final RefreshSessionRepository sessionRepository;
    private final AuthAccountRepository accountRepository;
    private final LoginService loginService;
    private final PendingPublisherParticipationAccess pendingParticipation;

    public JwtSessionValidator(RefreshSessionRepository sessionRepository,
                               AuthAccountRepository accountRepository,
                               LoginService loginService,
                               PendingPublisherParticipationAccess pendingParticipation) {
        this.sessionRepository = sessionRepository;
        this.accountRepository = accountRepository;
        this.loginService = loginService;
        this.pendingParticipation = pendingParticipation;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        long accountId;
        long sessionId;

        try {
            accountId = Long.parseLong(jwt.getSubject());
            sessionId = Long.parseLong(String.valueOf(jwt.getClaims().get("sid")));
        } catch (NumberFormatException exception) {
            return invalidToken();
        }

        Instant now = Instant.now();
        boolean usableSession = sessionRepository.findById(sessionId)
                .filter(session -> session.getAccountId().equals(accountId))
                .filter(session -> session.isUsableAt(now))
                .isPresent();

        if (!usableSession) {
            return invalidToken();
        }

        AuthAccount account = accountRepository.findById(accountId).orElse(null);
        if (account == null || !(loginService.canLogIn(account) || pendingParticipation.permits(account))) {
            return invalidToken();
        }

        Object tokenRole = jwt.getClaims().get("role");
        Object tokenProfileId = jwt.getClaims().get("profileId");
        if (!account.getRole().name().equals(tokenRole)
                || !Objects.equals(Objects.toString(account.getProfileId(), null),
                Objects.toString(tokenProfileId, null))) {
            return invalidToken();
        }

        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult invalidToken() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Invalid access token", null));
    }
}
