package ma.youcode.affiliatlink.offer.entity;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Set;
import static org.assertj.core.api.Assertions.*;

class OfferTest {
    @Test
    void shouldCreateOfferWithTimestampAndEmptyCollections() {
        Offer offer = new Offer(7L, "Java", "Course", "https://example.com", "TECH");
        assertThat(offer.getAdvertiserId()).isEqualTo(7L);
        assertThat(offer.getTitle()).isEqualTo("Java");
        assertThat(offer.getDescription()).isEqualTo("Course");
        assertThat(offer.getLandingUrl()).isEqualTo("https://example.com");
        assertThat(offer.getNiche()).isEqualTo("TECH");
        assertThat(offer.getCreatedAt()).isNotNull();
        assertThat(offer.getTags()).isEmpty();
        assertThat(offer.getCampaigns()).isEmpty();
    }

    @Test
    void shouldCopyAssignedTagsAndDeduplicateSameTag() {
        Offer offer = new Offer(7L, "Java", null, "https://example.com", "TECH");
        Tag tag = new Tag("java");
        Set<Tag> input = new HashSet<>(Set.of(tag));
        offer.setTags(input);
        input.clear();
        offer.getTags().add(tag);
        assertThat(offer.getTags()).containsExactly(tag);
    }

    @Test
    void shouldRequireAnIdForAnOfferReference() {
        assertThat(Offer.reference(7L).getId()).isEqualTo(7L);
        assertThatNullPointerException().isThrownBy(() -> Offer.reference(null));
    }
}
