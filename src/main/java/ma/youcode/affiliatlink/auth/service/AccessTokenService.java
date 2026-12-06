package ma.youcode.affiliatlink.auth.service;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;

import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

@Service
public class AccessTokenService {

    private static final long TTL_SECONDS = 900;

    private final JwtEncoder encoder;

    public AccessTokenService(@Value("${AUTH_JWT_SECRET}") String base64Secret) {
        byte[] secret = Base64.getDecoder().decode(base64Secret);
        if (secret.length < 32) {
            throw new IllegalArgumentException(
                    "AUTH_JWT_SECRET must contain at least 32 bytes");
        }

        var key = new SecretKeySpec(secret, "HmacSHA256");
        this.encoder = NimbusJwtEncoder.withSecretKey(key)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    public String createAccessToken(AuthAccount account, Long sessionId) {
        Instant now = Instant.now();

        var claims = JwtClaimsSet.builder()
                .issuer("affiliatlink")
                .audience(List.of("affiliatlink-api"))
                .subject(account.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(TTL_SECONDS))
                .claim("token_use", "access")
                .claim("role", account.getRole().name())
                .claim("sid", sessionId);

        if (account.getProfileId() != null) {
            claims.claim("profileId", account.getProfileId());
        }

        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build()))
                .getTokenValue();
    }
}