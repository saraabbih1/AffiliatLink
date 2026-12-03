package ma.youcode.affiliatlink.auth;

import ma.youcode.affiliatlink.auth.entity.AuthAccount;
import ma.youcode.affiliatlink.auth.repository.AuthAccountRepository;
import ma.youcode.affiliatlink.auth.enums.Role;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ma.youcode.affiliatlink.auth.LoginProfileStatus;

@Service
public class AuthAccountService {

    private final AuthAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public AuthAccountService(AuthAccountRepository repository,
                              PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    public void createPublisherAccount(Long profileId, String email, String password) {
        String passwordHash = passwordEncoder.encode(password);
        repository.save(new AuthAccount(email, passwordHash, Role.PUBLISHER, profileId));
    }
    public void createAdvertiserAccount(Long profileId, String email, String password) {
        String passwordHash = passwordEncoder.encode(password);
        repository.save(new AuthAccount(email, passwordHash, Role.ADVERTISER, profileId));
    }
}