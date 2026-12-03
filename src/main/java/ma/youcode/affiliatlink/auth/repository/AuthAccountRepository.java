package ma.youcode.affiliatlink.auth.repository;

import ma.youcode.affiliatlink.auth.entity.AuthAccount;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthAccountRepository extends JpaRepository<AuthAccount, Long> {

    Optional<AuthAccount> findByLoginEmail(String loginEmail);
}