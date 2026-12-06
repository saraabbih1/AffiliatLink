package ma.youcode.affiliatlink.profile;

import java.time.LocalDateTime;
import java.util.UUID;
import ma.youcode.affiliatlink.profile.dto.AdvertiserResponse;
import ma.youcode.affiliatlink.profile.dto.PublisherResponse;
import ma.youcode.affiliatlink.profile.entity.enums.Niche;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ProfileResponsePrivacyTest {
    @Test void publisherDiagnosticsDoNotContainPersonalFields() {
        String personal = UUID.randomUUID().toString();
        var value = new PublisherResponse(1L, personal, ProfileStatus.PENDING, LocalDateTime.now(),
                personal, personal, Niche.TECH, personal, personal);
        assertThat(value.toString().contains(personal)).isFalse();
    }
    @Test void advertiserDiagnosticsDoNotContainPersonalFields() {
        String personal = UUID.randomUUID().toString();
        var value = new AdvertiserResponse(1L, personal, ProfileStatus.PENDING, LocalDateTime.now(), personal, personal, personal);
        assertThat(value.toString().contains(personal)).isFalse();
    }
}
