package ma.youcode.affiliatlink.auth.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

import ma.youcode.affiliatlink.auth.dto.IssuedRefreshToken;
import ma.youcode.affiliatlink.auth.dto.LoginResponse;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.entity.RefreshSession;
import ma.youcode.affiliatlink.auth.exception.InvalidRefreshTokenException;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import ma.youcode.affiliatlink.auth.repository.RefreshSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final int TOKEN_LENGTH = 43;
    private static final long TTL_DAYS = 7;

    private final RefreshSessionRepository repository;
    private final AuthAccountRepository accountRepository;
    private final LoginService loginService;
    private final AccessTokenService accessTokenService;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshSessionRepository repository,
                               AuthAccountRepository accountRepository,
                               LoginService loginService,
                               AccessTokenService accessTokenService) {
        this.repository = repository;
        this.accountRepository = accountRepository;
        this.loginService = loginService;
        this.accessTokenService = accessTokenService;
    }

    public IssuedRefreshToken createRefreshToken(Long accountId) {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        String tokenHash = hashToken(randomBytes);
        Instant expiresAt = Instant.now().plus(TTL_DAYS, ChronoUnit.DAYS);

        RefreshSession session = repository.save(
                new RefreshSession(accountId, tokenHash, expiresAt));

        return new IssuedRefreshToken(token, session.getId());
    }

    @Transactional
    public LoginResponse refresh(String refreshToken) {
        byte[] tokenBytes = decodeRefreshToken(refreshToken);
        RefreshSession session = repository.findByTokenHash(hashToken(tokenBytes))
                .orElseThrow(InvalidRefreshTokenException::new);

        if (!session.isUsableAt(Instant.now())) {
            throw new InvalidRefreshTokenException();
        }

        AuthAccount account = accountRepository.findById(session.getAccountId())
                .orElseThrow(InvalidRefreshTokenException::new);

        if (!loginService.canLogIn(account)) {
            throw new InvalidRefreshTokenException();
        }

        session.revoke(Instant.now());

        IssuedRefreshToken issued = createRefreshToken(account.getId());
        String accessToken = accessTokenService.createAccessToken(account, issued.sessionId());

        return new LoginResponse(accessToken, issued.token());
    }

    @Transactional
    public void logout(String refreshToken) {
        byte[] tokenBytes = decodeRefreshToken(refreshToken);
        RefreshSession session = repository.findByTokenHash(hashToken(tokenBytes))
                .orElseThrow(InvalidRefreshTokenException::new);

        Instant now = Instant.now();
        if (session.isUsableAt(now)) {
            session.revoke(now);
        }
    }

    private byte[] decodeRefreshToken(String token) {
        if (token == null || token.length() != TOKEN_LENGTH) {
            throw new InvalidRefreshTokenException();
        }

        byte[] tokenBytes;
        try {
            tokenBytes = Base64.getUrlDecoder().decode(token);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRefreshTokenException();
        }

        String canonicalToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);

        if (tokenBytes.length != TOKEN_BYTES || !canonicalToken.equals(token)) {
            throw new InvalidRefreshTokenException();
        }

        return tokenBytes;
    }

    private String hashToken(byte[] tokenBytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(tokenBytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}