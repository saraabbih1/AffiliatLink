package ma.youcode.affiliatlink.auth.repository;

import ma.youcode.affiliatlink.auth.entity.RefreshSession;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, Long> {
}