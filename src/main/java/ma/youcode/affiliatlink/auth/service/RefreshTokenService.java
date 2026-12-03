package ma.youcode.affiliatlink.auth.service;

import ma.youcode.affiliatlink.auth.entity.RefreshSession;
import ma.youcode.affiliatlink.auth.repository.RefreshSessionRepository;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

@Service
public class RefreshTokenService {

    private final RefreshSessionRepository repository;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshSessionRepository repository) {
        this.repository = repository;
    }

    public String createRefreshToken(Long accountId) {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        String tokenHash = hashToken(randomBytes);
        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);

        repository.save(new RefreshSession(accountId, tokenHash, expiresAt));

        return token;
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