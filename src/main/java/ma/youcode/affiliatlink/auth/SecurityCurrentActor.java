package ma.youcode.affiliatlink.auth;

import java.util.Objects;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SecurityCurrentActor implements CurrentActor {
    @Override
    public Long requireAdvertiserProfileId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()
                || jwt.getAuthorities().stream().noneMatch(a -> "ROLE_ADVERTISER".equals(a.getAuthority()))) {
            throw new ForbiddenOperationException();
        }
        Object profileId = jwt.getToken().getClaims().get("profileId");
        if (!(profileId instanceof Number number) || number.longValue() <= 0) {
            throw new ForbiddenOperationException();
        }
        return number.longValue();
    }

    @Override
    public void requireOwnership(Long advertiserId) {
        if (!Objects.equals(requireAdvertiserProfileId(), advertiserId)) {
            throw new ForbiddenOperationException();
        }
    }
}
