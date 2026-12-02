
package ma.youcode.affiliatlink.offer.repository;

import ma.youcode.affiliatlink.offer.entity.Offer;
import ma.youcode.affiliatlink.offer.specification.OfferSpecification;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import ma.youcode.affiliatlink.config.TestcontainersConfiguration;
import ma.youcode.affiliatlink.offer.entity.Tag;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Sort;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class OfferRepositoryIT {

    @Autowired
    private OfferRepository offerRepository;
    @Autowired private TagRepository tagRepository;
    @Autowired private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        offerRepository.save(new Offer(
                10L,
                "Java Spring Boot",
                "Backend course",
                "https://example.com/java",
                "Technology"
        ));

        offerRepository.save(new Offer(
                10L,
                "React Development",
                "Frontend course",
                "https://example.com/react",
                "Technology"
        ));

        offerRepository.save(new Offer(
                20L,
                "Healthy Recipes",
                "Food content",
                "https://example.com/food",
                "Lifestyle"
        ));

        offerRepository.flush();
    }

    @Test
    void shouldFindAdvertiserIdByOfferId() {
        Offer offer = offerRepository.findAll().stream()
                .filter(o -> o.getTitle().equals("Java Spring Boot"))
                .findFirst()
                .orElseThrow();

        assertThat(offerRepository.findAdvertiserIdById(offer.getId()))
                .contains(10L);
    }

    @Test
    void shouldReturnEmptyWhenOfferDoesNotExist() {
        assertThat(offerRepository.findAdvertiserIdById(-999L))
                .isEmpty();
    }

    @Test
    void shouldFindOfferIdsByAdvertiserId() {
        List<Long> ids = offerRepository.findOfferIdsByAdvertiserId(10L);

        assertThat(ids).hasSize(2);
    }

    @Test
    void shouldReturnEmptyListForUnknownAdvertiser() {
        assertThat(offerRepository.findOfferIdsByAdvertiserId(-999L))
                .isEmpty();
    }

    @Test
    void shouldFilterOffersByAdvertiserId() {
        List<Offer> offers = offerRepository.findAll(
                OfferSpecification.hasAdvertiserId(10L)
        );

        assertThat(offers).hasSize(2);
        assertThat(offers)
                .extracting(Offer::getAdvertiserId)
                .containsOnly(10L);
    }

    @Test
    void shouldFilterOffersByNicheIgnoringCase() {
        List<Offer> offers = offerRepository.findAll(
                OfferSpecification.hasNiche(" TECHNOLOGY ")
        );

        assertThat(offers).hasSize(2);
    }

    @Test
    void shouldFilterOffersByKeywordIgnoringCase() {
        List<Offer> offers = offerRepository.findAll(
                OfferSpecification.hasKeyword(" JAVA ")
        );

        assertThat(offers)
                .extracting(Offer::getTitle)
                .containsExactly("Java Spring Boot");
    }

    @Test
    void shouldCombineMultipleFilters() {
        List<Offer> offers = offerRepository.findAll(
                OfferSpecification.hasAdvertiserId(10L)
                        .and(OfferSpecification.hasNiche("Technology"))
                        .and(OfferSpecification.hasKeyword("React"))
        );

        assertThat(offers)
                .extracting(Offer::getTitle)
                .containsExactly("React Development");
    }

    @Test
    void shouldReturnAllOffersWhenFiltersAreNull() {
        List<Offer> offers = offerRepository.findAll(
                OfferSpecification.hasAdvertiserId(null)
                        .and(OfferSpecification.hasNiche(null))
                        .and(OfferSpecification.hasKeyword(null))
                        .and(OfferSpecification.hasTag(null))
        );

        assertThat(offers).hasSize(3);
    }

    @Test
    void shouldReturnPaginatedOffers() {
        Page<Offer> page = offerRepository.findAll(
                OfferSpecification.hasNiche("Technology"),
                PageRequest.of(0, 1)
        );

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void shouldFilterBySharedTagIgnoringCaseWithoutDuplicateOffers() {
        // Given
        tagRepository.insertIfAbsent("java");
        tagRepository.insertIfAbsent("java");
        Tag tag = tagRepository.findByName("java").orElseThrow();
        List<Offer> offers = offerRepository.findAll(OfferSpecification.hasAdvertiserId(10L));
        offers.forEach(offer -> offer.setTags(Set.of(tag)));
        offerRepository.flush();
        entityManager.clear();
        // When
        List<Offer> found = offerRepository.findAll(OfferSpecification.hasTag(" JAVA "), Sort.by("title"));
        // Then
        assertThat(found).extracting(Offer::getTitle).containsExactly("Java Spring Boot", "React Development");
        assertThat(tagRepository.count()).isEqualTo(1);
        assertThat(found).allSatisfy(offer -> assertThat(offer.getTags()).extracting(Tag::getId).containsExactly(tag.getId()));
    }

    @Test
    void shouldCombineAllFourCriteriaIncludingTag() {
        Tag tag = tagRepository.saveAndFlush(new Tag("java"));
        Offer java = offerRepository.findAll(OfferSpecification.hasKeyword("Java")).get(0);
        java.setTags(Set.of(tag));
        offerRepository.flush();
        assertThat(offerRepository.findAll(OfferSpecification.hasAdvertiserId(10L)
                .and(OfferSpecification.hasNiche("Technology"))
                .and(OfferSpecification.hasTag("java"))
                .and(OfferSpecification.hasKeyword("Spring"))))
                .extracting(Offer::getId).containsExactly(java.getId());
    }

    @Test
    void shouldReturnAllOffersForBlankFilters() {
        assertThat(offerRepository.findAll(OfferSpecification.hasNiche(" ")
                .and(OfferSpecification.hasTag(" ")).and(OfferSpecification.hasKeyword(" ")))).hasSize(3);
    }

    @Test
    void shouldSortAndReadSecondPage() {
        Page<Offer> first = offerRepository.findAll(PageRequest.of(0, 2, Sort.by("title")));
        Page<Offer> second = offerRepository.findAll(PageRequest.of(1, 2, Sort.by("title")));
        assertThat(first).extracting(Offer::getTitle).containsExactly("Healthy Recipes", "Java Spring Boot");
        assertThat(second).extracting(Offer::getTitle).containsExactly("React Development");
        assertThat(second.getTotalElements()).isEqualTo(3);
        assertThat(second.getTotalPages()).isEqualTo(2);
        assertThat(offerRepository.findAll(Sort.by("title").descending())).extracting(Offer::getTitle)
                .containsExactly("React Development", "Java Spring Boot", "Healthy Recipes");
    }

    @Test
    void shouldLockExistingOfferAndReturnEmptyForUnknownOffer() {
        Long id = offerRepository.findAll().get(0).getId();
        assertThat(offerRepository.findByIdForUpdate(id)).isPresent();
        assertThat(offerRepository.findByIdForUpdate(-1L)).isEmpty();
    }
}
