package ma.youcode.affiliatlink.auth.service;

import java.util.UUID;

import ma.youcode.affiliatlink.auth.LoginProfileStatus;
import ma.youcode.affiliatlink.auth.dto.LoginRequest;
import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.auth.exception.InvalidLoginException;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class LoginService {

    private final AuthAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final LoginProfileStatus profileStatus;
    private final String dummyPasswordHash;

    public LoginService(AuthAccountRepository repository,
                        PasswordEncoder passwordEncoder,
                        LoginProfileStatus profileStatus) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.profileStatus = profileStatus;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public AuthAccount authenticate(LoginRequest request) {
        AuthAccount account = repository.findByLoginEmail(request.email())
                .orElse(null);

        String passwordHash = account == null
                ? dummyPasswordHash
                : account.getPasswordHash();

        boolean passwordMatches = passwordEncoder.matches(request.password(), passwordHash);

        if (account == null || !passwordMatches || !(canLogIn(account) || isPendingPublisher(account))) {
            throw new InvalidLoginException();
        }

        return account;
    }

    boolean canLogIn(AuthAccount account) {
        if (!account.isEnabled()) {
            return false;
        }

        Long profileId = account.getProfileId();
        return profileId == null
                ? account.getRole() == Role.ADMIN
                : profileStatus.isActive(profileId);
    }

    /** Does not grant refresh or general API access; this is only a limited login eligibility. */
    boolean isPendingPublisher(AuthAccount account) {
        return account.isEnabled() && account.getRole() == Role.PUBLISHER
                && account.getProfileId() != null
                && profileStatus.isPendingPublisher(account.getProfileId());
    }
}
