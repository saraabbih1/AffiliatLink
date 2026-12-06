package ma.youcode.affiliatlink.auth.service;

import java.time.Duration;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import static ma.youcode.affiliatlink.support.JwtTestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccessTokenServiceTest {
    @Test void issuedAccessIsSignedAndCarriesSeparateAccountProfileAndSessionIds() {
        byte[] key = key(32);
        var account = mock(AuthAccount.class);
        when(account.getId()).thenReturn(42L);
        when(account.getRole()).thenReturn(Role.ADVERTISER);
        when(account.getProfileId()).thenReturn(88L);
        String value = new AccessTokenService(encoded(key)).createAccessToken(account, 11L);
        var jwt = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build().decode(value);
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("profileId")).isEqualTo("88");
        assertThat(jwt.getClaimAsString("sid")).isEqualTo("11");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADVERTISER");
        assertThat(jwt.getClaimAsString("token_use")).isEqualTo("access");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("affiliatlink");
        assertThat(jwt.getAudience()).contains("affiliatlink-api");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()).getSeconds()).isEqualTo(900L);
        assertThat(jwt.getHeaders().get("alg")).isEqualTo("HS256");
    }

    @Test void adminAccessDoesNotInventACommercialProfile() {
        byte[] key = key(32);
        var account = mock(AuthAccount.class);
        when(account.getId()).thenReturn(42L);
        when(account.getRole()).thenReturn(Role.ADMIN);
        when(account.getProfileId()).thenReturn(null);
        var jwt = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256")).build()
                .decode(new AccessTokenService(encoded(key)).createAccessToken(account, 11L));
        assertThat(jwt.hasClaim("profileId")).isFalse();
    }

    @Test void shortOrMalformedSigningKeysAreRefused() {
        assertThatThrownBy(() -> new AccessTokenService(encoded(key(16)))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AccessTokenService("!")).isInstanceOf(IllegalArgumentException.class);
    }
}
