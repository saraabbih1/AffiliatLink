package ma.youcode.affiliatlink.auth;

import java.util.List;
import java.util.UUID;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import static org.assertj.core.api.Assertions.*;

class SecurityCurrentActorTest {
    final SecurityCurrentActor actor = new SecurityCurrentActor();
    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @Test void ownerUsesProfileIdNotAccountSubject() {
        authenticated("ADVERTISER", 88L);
        assertThat(actor.requireAdvertiserProfileId()).isEqualTo(88L);
        assertThatCode(() -> actor.requireOwnership(88L)).doesNotThrowAnyException();
        assertThatThrownBy(() -> actor.requireOwnership(42L)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test void publisherUsesTheProfileClaimInsteadOfTheAccountSubject() {
        // Arrange
        authenticated("PUBLISHER", 91L);
        // Act
        Long publisherId = actor.requirePublisherProfileId();
        // Assert
        assertThat(publisherId).isEqualTo(91L);
    }

    @ParameterizedTest @ValueSource(strings = {"ADVERTISER", "ADMIN"})
    void anotherRoleCannotSupplyAPublisher(String role) {
        // Arrange
        authenticated(role, 91L);
        // Act / Assert
        assertThatThrownBy(actor::requirePublisherProfileId).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test void missingAuthenticationCannotSupplyAnActor() {
        assertThatThrownBy(actor::requireAdvertiserProfileId).isInstanceOf(ForbiddenOperationException.class);
    }

    @ParameterizedTest @ValueSource(strings = {"PUBLISHER", "ADMIN"})
    void anotherRoleCannotWriteEvenWithMatchingProfileId(String role) {
        authenticated(role, 88L);
        assertThatThrownBy(() -> actor.requireOwnership(88L)).isInstanceOf(ForbiddenOperationException.class);
    }

    @ParameterizedTest @ValueSource(longs = {0L, -1L})
    void nonPositiveProfileIdIsRefused(long profileId) {
        authenticated("ADVERTISER", profileId);
        assertThatThrownBy(actor::requireAdvertiserProfileId).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test void malformedProfileClaimIsRefused() {
        authenticated("ADVERTISER", "invalid");
        assertThatThrownBy(actor::requireAdvertiserProfileId).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test void unauthenticatedTokenCannotSupplyAnActor() {
        var token = authenticated("ADVERTISER", 88L);
        token.setAuthenticated(false);
        assertThatThrownBy(actor::requireAdvertiserProfileId).isInstanceOf(ForbiddenOperationException.class);
    }

    private JwtAuthenticationToken authenticated(String role, Object profileId) {
        var jwt = Jwt.withTokenValue(UUID.randomUUID().toString()).header("alg", "HS256")
                .subject("42").claim("role", role).claim("profileId", profileId).build();
        var token = new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContextHolder.getContext().setAuthentication(token);
        return token;
    }
}
