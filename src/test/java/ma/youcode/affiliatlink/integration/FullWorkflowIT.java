package ma.youcode.affiliatlink.integration;

import ma.youcode.affiliatlink.config.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real HTTP contracts, services, mappers, event listeners and PostgreSQL; no application mocks. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FullWorkflowIT {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void shouldRegisterAdvertiserAndReadItsPendingProfile() throws Exception {
        // Given / When
        String email = uniqueEmail();
        long id = registerAdvertiser(email);
        // Then
        mvc.perform(get("/api/advertisers/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.companyName").value("Company")).andExpect(jsonPath("$.status").value("PENDING"));
        assertThat(jdbc.queryForObject("select status from profile_profiles where id=?", String.class, id)).isEqualTo("PENDING");
    }

    @Test
    void shouldRejectDoubleRegistrationAndPersistExactlyOneProfile() throws Exception {
        String email = uniqueEmail();
        long first = registerAdvertiser(email);
        mvc.perform(post("/api/advertisers").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(advertiser(email))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("An account already uses this email address"))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
        assertThat(jdbc.queryForObject("select count(*) from profile_profiles where email=?", Long.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select id from profile_profiles where email=?", Long.class, email)).isEqualTo(first);
    }

    @Test
    void shouldActivateTwoCampaignsSuccessivelyAndPersistOnlyTheLatestActive() throws Exception {
        // Given
        long advertiser = activeAdvertiser();
        long offer = createOffer(advertiser, "Campaign offer", Set.of(" Java ", "JAVA"));
        long first = createCampaign(offer, "First");
        long second = createCampaign(offer, "Second");
        assertThat(campaignStatus(first)).isEqualTo("DRAFT");
        assertThat(campaignStatus(second)).isEqualTo("DRAFT");
        // When
        changeCampaignStatus(first, "ACTIVE");
        assertThat(campaignStatus(first)).isEqualTo("ACTIVE");
        changeCampaignStatus(second, "ACTIVE");
        // Then
        assertThat(campaignStatus(first)).isEqualTo("PAUSED");
        assertThat(campaignStatus(second)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select count(*) from offer_campaigns where offer_id=? and status='ACTIVE'", Long.class, offer)).isEqualTo(1);
        mvc.perform(get("/api/offres/{id}", offer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.tags.length()").value(1)).andExpect(jsonPath("$.tags[0]").value("java"))
                .andExpect(jsonPath("$.campaigns.length()").value(2));
    }

    @Test
    void shouldSearchPageAndSortOffersThroughTheApi() throws Exception {
        // Given
        long advertiser = activeAdvertiser();
        long first = createOffer(advertiser, "A Java course", Set.of("JAVA"));
        long second = createOffer(advertiser, "B Java course", Set.of("java"));
        createOffer(advertiser, "C Other course", Set.of("other"));
        // When / Then
        mvc.perform(get("/api/offres").param("advertiserId", Long.toString(advertiser)).param("niche", " tech ")
                        .param("tag", " JAVA ").param("keyword", "java").param("size", "1").param("sort", "title,asc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(first))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.number").value(0));
        mvc.perform(get("/api/offres").param("advertiserId", Long.toString(advertiser)).param("tag", "java")
                        .param("page", "1").param("size", "1").param("sort", "title,asc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(second))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.number").value(1));
        assertThat(jdbc.queryForList("select tag_id from offer_offer_tags where offer_id in (?,?)", Long.class, first, second))
                .hasSize(2).allSatisfy(tagId -> assertThat(tagId).isPositive());
        assertThat(jdbc.queryForObject("select count(distinct tag_id) from offer_offer_tags where offer_id in (?,?)", Long.class, first, second))
                .isEqualTo(1);
    }

    @Test
    void shouldPauseSuspendedAdvertisersCampaignsAndLeaveOtherAdvertisersUntouched() throws Exception {
        // Given
        long advertiser = activeAdvertiser();
        long firstOffer = createOffer(advertiser, "First offer", Set.of());
        long secondOffer = createOffer(advertiser, "Second offer", Set.of());
        long first = createCampaign(firstOffer, "First active");
        long second = createCampaign(secondOffer, "Second active");
        long draft = createCampaign(firstOffer, "Draft");
        long otherAdvertiser = activeAdvertiser();
        long other = createCampaign(createOffer(otherAdvertiser, "Other offer", Set.of()), "Other active");
        changeCampaignStatus(first, "ACTIVE");
        changeCampaignStatus(second, "ACTIVE");
        changeCampaignStatus(other, "ACTIVE");
        // When
        changeProfileStatus(advertiser, "SUSPENDED");
        // Then — each query reads committed state after the asynchronous listener transaction.
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(campaignStatus(first)).isEqualTo("PAUSED");
            assertThat(campaignStatus(second)).isEqualTo("PAUSED");
        });
        assertThat(campaignStatus(draft)).isEqualTo("DRAFT");
        assertThat(campaignStatus(other)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select status from profile_profiles where id=?", String.class, advertiser)).isEqualTo("SUSPENDED");
        assertThat(jdbc.queryForObject("select status from profile_profiles where id=?", String.class, otherAdvertiser)).isEqualTo("ACTIVE");
    }

    @Test
    void shouldRejectUnknownAndInactiveAdvertisersWithoutPersistingOffers() throws Exception {
        long inactive = registerAdvertiser(uniqueEmail());
        mvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(offer(inactive, "Rejected", Set.of()))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
        mvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(offer(Long.MAX_VALUE, "Rejected", Set.of()))))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Advertiser not found"));
        assertThat(jdbc.queryForObject("select count(*) from offer_offers where advertiser_id in (?,?)", Long.class, inactive, Long.MAX_VALUE)).isZero();
    }

    private long activeAdvertiser() throws Exception {
        long id = registerAdvertiser(uniqueEmail());
        changeProfileStatus(id, "ACTIVE");
        return id;
    }

    private long registerAdvertiser(String email) throws Exception {
        return postForId("/api/advertisers", advertiser(email));
    }

    private Map<String, Object> advertiser(String email) {
        return Map.of("email", email, "companyName", "Company", "sector", "Tech", "website", "https://example.com");
    }

    private Map<String, Object> offer(long advertiser, String title, Set<String> tags) {
        return Map.of("advertiserId", advertiser, "title", title, "landingUrl", "https://example.com", "niche", "TECH", "tags", tags);
    }

    private long createOffer(long advertiser, String title, Set<String> tags) throws Exception {
        return postForId("/api/offres", offer(advertiser, title, tags));
    }

    private long createCampaign(long offer, String name) throws Exception {
        return postForId("/api/offres/" + offer + "/campaigns", Map.of("name", name,
                "startDate", LocalDate.now().minusDays(1).toString(), "endDate", LocalDate.now().plusDays(10).toString(),
                "budget", 100, "payoutModel", "CPC", "payoutValue", 1));
    }

    private long postForId(String path, Object request) throws Exception {
        String body = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode response = json.readTree(body);
        assertThat(response.path("id").asLong()).isPositive();
        return response.path("id").asLong();
    }

    private void changeProfileStatus(long id, String status) throws Exception {
        mvc.perform(patch("/api/admin/profiles/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("status", status)))).andExpect(status().isNoContent());
    }

    private void changeCampaignStatus(long id, String status) throws Exception {
        mvc.perform(patch("/api/campaigns/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("status", status)))).andExpect(status().isNoContent());
    }

    private String campaignStatus(long id) {
        return jdbc.queryForObject("select status from offer_campaigns where id=?", String.class, id);
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@test.com";
    }
}
