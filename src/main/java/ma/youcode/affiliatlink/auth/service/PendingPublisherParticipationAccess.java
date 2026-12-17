package ma.youcode.affiliatlink.auth.service;

import jakarta.servlet.http.HttpServletRequest;

import ma.youcode.affiliatlink.auth.entity.AuthAccount;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Restricts the PENDING exception to one HTTP method and one existing endpoint. */
@Component
public class PendingPublisherParticipationAccess {
    private final LoginService login;
    private final ObjectProvider<HttpServletRequest> requests;

    public PendingPublisherParticipationAccess(
            LoginService login, ObjectProvider<HttpServletRequest> requests) {
        this.login = login;
        this.requests = requests;
    }

    public boolean permits(AuthAccount account) {
        HttpServletRequest request = requests.getIfAvailable();
        if (request == null || !"POST".equals(request.getMethod())) return false;
        String path = request.getServletPath();
        if (path.isEmpty())
            path = request.getRequestURI().substring(request.getContextPath().length());
        return path.matches("/api/v1/campaigns/[^/]+/participations")
                && login.isPendingPublisher(account);
    }
}
