
package ma.youcode.affiliatlink.profile.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.List;
import ma.youcode.affiliatlink.profile.entity.Publisher;
import ma.youcode.affiliatlink.profile.entity.Advertiser;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;

import ma.youcode.affiliatlink.profile.entity.Profile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProfileRepository extends JpaRepository<Profile, Long> {

    Optional<Profile> findByEmail(String email);

    @Query("select p from Publisher p")
    List<Publisher> findPublishers();

    @Query("select a from Advertiser a")
    List<Advertiser> findAdvertisers();

    @Query(
            "select p.email from Publisher p where p.status = :status")
    List<String> findPublisherEmailsByStatus(
            ProfileStatus status);
}
