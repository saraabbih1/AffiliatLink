package ma.youcode.affiliatlink.auth.config;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;

import ma.youcode.affiliatlink.auth.service.JwtSessionValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

@Configuration
public class JwtConfig {

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${AUTH_JWT_SECRET}") String base64Secret,
            JwtSessionValidator sessionValidator
    ) {
        byte[] secret = Base64.getDecoder().decode(base64Secret);
        var key = new SecretKeySpec(secret, "HmacSHA256");

        var decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        var audienceValidator = new JwtClaimValidator<List<String>>(
                "aud", audience -> audience != null && audience.contains("affiliatlink-api"));

        var usageValidator = new JwtClaimValidator<String>(
                "token_use", "access"::equals);

        var expirationRequired = new JwtClaimValidator<Instant>(
                "exp", expiration -> expiration != null);

        OAuth2TokenValidator<Jwt> claimsValidator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("affiliatlink"),
                audienceValidator,
                usageValidator,
                expirationRequired
        );

        decoder.setJwtValidator(jwt -> {
            var result = claimsValidator.validate(jwt);
            if (result.hasErrors()) {
                return result;
            }

            return sessionValidator.validate(jwt);
        });

        return decoder;
    }
}