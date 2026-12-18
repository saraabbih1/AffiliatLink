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
        return requireProfileId("ROLE_ADVERTISER");
    }

    @Override
    public Long requirePublisherProfileId() {
        return requireProfileId("ROLE_PUBLISHER");
    }

    private Long requireProfileId(String authority) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()
                || jwt.getAuthorities().stream().noneMatch(a -> authority.equals(a.getAuthority()))) {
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
