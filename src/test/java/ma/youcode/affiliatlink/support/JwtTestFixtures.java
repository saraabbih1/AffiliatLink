package ma.youcode.affiliatlink.support;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

public final class JwtTestFixtures {
    private JwtTestFixtures() {}

    public static byte[] key(int size) {
        byte[] key = new byte[size];
        new SecureRandom().nextBytes(key);
        return key;
    }

    public static String encoded(byte[] key) { return Base64.getEncoder().encodeToString(key); }

    public static Map<String, Object> claims() {
        var claims = new HashMap<String, Object>();
        claims.put("sub", "42");
        claims.put("iss", "affiliatlink");
        claims.put("aud", List.of("affiliatlink-api"));
        claims.put("iat", Instant.now().minusSeconds(300));
        claims.put("exp", Instant.now().plusSeconds(300));
        claims.put("role", "ADVERTISER");
        claims.put("profileId", 88L);
        claims.put("sid", 11L);
        claims.put("token_use", "access");
        return claims;
    }

    public static String signed(Map<String, Object> claims, byte[] key, MacAlgorithm algorithm) {
        var encoder = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256")).algorithm(algorithm).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(algorithm).build(),
                JwtClaimsSet.builder().claims(c -> c.putAll(claims)).build())).getTokenValue();
    }
}
