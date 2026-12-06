package ma.youcode.affiliatlink.auth.config;

import java.time.Instant;
import java.util.List;
import ma.youcode.affiliatlink.auth.service.JwtSessionValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import static ma.youcode.affiliatlink.support.JwtTestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtConfigTest {
    final byte[] key = key(32);
    final JwtSessionValidator sessions = mock(JwtSessionValidator.class);
    final JwtDecoder decoder = new JwtConfig().jwtDecoder(encoded(key), sessions);

    @Test void validSignatureAndClaimsReachTheSessionValidator() {
        when(sessions.validate(any())).thenReturn(OAuth2TokenValidatorResult.success());
        var jwt = decoder.decode(signed(claims(), key, MacAlgorithm.HS256));
        assertThat(jwt.getSubject()).isEqualTo("42");
        verify(sessions).validate(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"issuer", "audience", "usage", "missingIssuer", "missingAudience", "missingUsage", "expired", "missingExpiration", "notBefore"})
    void badClaimsAreRefusedBeforeAnySessionLookup(String scenario) {
        var claims = claims();
        switch (scenario) {
            case "issuer" -> claims.put("iss", "other");
            case "audience" -> claims.put("aud", List.of("other"));
            case "usage" -> claims.put("token_use", "refresh");
            case "missingIssuer" -> claims.remove("iss");
            case "missingAudience" -> claims.remove("aud");
            case "missingUsage" -> claims.remove("token_use");
            case "expired" -> claims.put("exp", Instant.now().minusSeconds(120));
            case "missingExpiration" -> claims.remove("exp");
            case "notBefore" -> claims.put("nbf", Instant.now().plusSeconds(120));
            default -> throw new IllegalArgumentException(scenario);
        }
        assertThatThrownBy(() -> decoder.decode(signed(claims, key, MacAlgorithm.HS256))).isInstanceOf(JwtException.class);
        verifyNoInteractions(sessions);
    }

    @Test void wrongSignatureAndDisallowedAlgorithmAreRefused() {
        assertThatThrownBy(() -> decoder.decode(signed(claims(), key(32), MacAlgorithm.HS256))).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> decoder.decode(signed(claims(), key(64), MacAlgorithm.HS512))).isInstanceOf(JwtException.class);
        verifyNoInteractions(sessions);
    }

    @Test void revokedSessionRefusalIsNotBypassedByValidCryptography() {
        when(sessions.validate(any())).thenReturn(OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token")));
        assertThatThrownBy(() -> decoder.decode(signed(claims(), key, MacAlgorithm.HS256))).isInstanceOf(JwtValidationException.class);
    }
}
