package ma.youcode.affiliatlink.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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