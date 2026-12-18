package ma.youcode.affiliatlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import jakarta.servlet.http.HttpServletRequest;

import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;

class PendingPublisherParticipationAccessTest {
    final LoginService login = mock(LoginService.class);

    @SuppressWarnings("unchecked")
    final ObjectProvider<HttpServletRequest> requests = mock(ObjectProvider.class);

    final PendingPublisherParticipationAccess access =
            new PendingPublisherParticipationAccess(login, requests);
    final AuthAccount account = new AuthAccount("pending@example.test", "hash", Role.PUBLISHER, 7L);

    @Test
    void permitsOnlyThePendingPublisherParticipationPost() {
        // Arrange
        request("POST", "/api/v1/campaigns/4/participations");
        when(login.isPendingPublisher(account)).thenReturn(true);
        // Act / Assert
        assertThat(access.permits(account)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/api/v1/campaigns/4/participations",
        "POST,/api/v1/postbacks",
        "GET,/api/offres",
        "POST,/api/v1/campaigns/4/participations/extra",
        "POST,/api/auth/refresh"
    })
    void cannotGrantAnExceptionOnOtherRoutesOrMethods(String method, String path) {
        // Arrange
        request(method, path);
        // Act / Assert
        assertThat(access.permits(account)).isFalse();
        verifyNoInteractions(login);
    }

    @Test
    void neverPermitsASuspendedProfile() {
        // Arrange
        request("POST", "/api/v1/campaigns/4/participations");
        when(login.isPendingPublisher(account)).thenReturn(false);
        // Act / Assert
        assertThat(access.permits(account)).isFalse();
    }

    private void request(String method, String path) {
        var request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        when(requests.getIfAvailable()).thenReturn(request);
    }
}
