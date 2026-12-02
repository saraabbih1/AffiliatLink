
package ma.youcode.affiliatlink.profile;

import ma.youcode.affiliatlink.config.TestcontainersConfiguration;
import ma.youcode.affiliatlink.profile.entity.Publisher;
import ma.youcode.affiliatlink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import ma.youcode.affiliatlink.profile.entity.enums.Niche;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import ma.youcode.affiliatlink.profile.entity.Advertiser;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class ProfileRepositoryIT {

    @Autowired
    private ProfileRepository profileRepository;

    @Test
    void shouldFindProfileByEmail() {

        Publisher publisher = new Publisher();
        publisher.setEmail("publisher@test.com");
        publisher.setFirstName("Sara");
        publisher.setLastName("Abbih");
        publisher.setNiche(Niche.TECH);
        publisher.setCountry("Morocco");

        profileRepository.saveAndFlush(publisher);


        var result = profileRepository.findByEmail("publisher@test.com");


        assertThat(result).isPresent();
        assertThat(result.get().getEmail()).isEqualTo("publisher@test.com");
    }
    @Test
    void shouldReturnEmptyWhenEmailDoesNotExist() {

        var result = profileRepository.findByEmail("unknown@test.com");

        assertThat(result).isEmpty();
    }

    @Test
    void shouldSeparateProfileSubtypesAndSelectOnlyActivePublisherEmails() {
        // Given
        Publisher active = publisher("active@test.com");
        active.changeStatus(ProfileStatus.ACTIVE);
        Publisher pending = publisher("pending@test.com");
        Publisher suspended = publisher("suspended@test.com");
        suspended.changeStatus(ProfileStatus.ACTIVE);
        suspended.changeStatus(ProfileStatus.SUSPENDED);
        Advertiser advertiser = new Advertiser();
        advertiser.setEmail("advertiser@test.com");
        advertiser.setCompanyName("Company");
        advertiser.setSector("Tech");
        advertiser.changeStatus(ProfileStatus.ACTIVE);
        profileRepository.saveAllAndFlush(java.util.List.of(active, pending, suspended, advertiser));
        // When / Then
        assertThat(profileRepository.findPublishers()).extracting(Publisher::getEmail)
                .containsExactlyInAnyOrder("active@test.com", "pending@test.com", "suspended@test.com");
        assertThat(profileRepository.findAdvertisers()).extracting(Advertiser::getEmail).containsExactly("advertiser@test.com");
        assertThat(profileRepository.findPublisherEmailsByStatus(ProfileStatus.ACTIVE)).containsExactly("active@test.com");
    }

    @Test
    void shouldEnforceUniqueEmailAcrossSubtypes() {
        profileRepository.saveAndFlush(publisher("same@test.com"));
        Advertiser advertiser = new Advertiser();
        advertiser.setEmail("same@test.com");
        advertiser.setCompanyName("Company");
        advertiser.setSector("Tech");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> profileRepository.saveAndFlush(advertiser))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private Publisher publisher(String email) {
        Publisher publisher = new Publisher();
        publisher.setEmail(email);
        publisher.setFirstName("Sara");
        publisher.setLastName("Abbih");
        publisher.setNiche(Niche.TECH);
        publisher.setCountry("Morocco");
        return publisher;
    }
}
