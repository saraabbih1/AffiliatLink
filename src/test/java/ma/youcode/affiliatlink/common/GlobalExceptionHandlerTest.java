package ma.youcode.affiliatlink.common;

import ma.youcode.affiliatlink.offer.controller.CampaignController;
import ma.youcode.affiliatlink.offer.controller.OfferController;
import ma.youcode.affiliatlink.offer.service.CampaignService;
import ma.youcode.affiliatlink.offer.service.OfferService;
import ma.youcode.affiliatlink.profile.controllers.ProfileController;
import ma.youcode.affiliatlink.profile.services.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** HTTP error contracts, using real controllers without a database or a Spring application context. */
@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {
    @Mock private ProfileService profileService;
    @Mock private OfferService offerService;
    @Mock private CampaignService campaignService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProfileController(profileService),
                        new OfferController(offerService), new CampaignController(campaignService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }


    @Test
    void identifiesInvalidPaginationField() throws Exception {
        mvc.perform(get("/api/offres?page=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("page"));
    }
    @Test
    void returnsAllInvalidFieldsWithoutExposingRejectedValues() throws Exception {
        mvc.perform(post("/api/publishers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"private-invalid-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.instance").value("/api/publishers"))
                .andExpect(jsonPath("$.errors[*].field").value(
                        containsInAnyOrder("email", "firstName", "lastName", "niche", "country", "password")))
                .andExpect(content().string(not(containsString("private-invalid-email"))));
    }
    @Test
    void explainsInvalidEnumQueryParameter() throws Exception {
        mvc.perform(get("/api/campaigns?status=UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("ACTIVE")));
    }

    @Test
    void identifiesMissingQueryParameter() throws Exception {
        mvc.perform(get("/api/campaigns"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"));
    }

    @Test
    void returnsClearMalformedJsonError() throws Exception {
        mvc.perform(post("/api/publishers").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));
    }

    @Test
    void explainsInvalidStatusInsideJsonBody() throws Exception {
        mvc.perform(patch("/api/campaigns/1/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("ACTIVE")));
    }

    @Test
    void explainsInvalidDateInsideJsonBody() throws Exception {
        mvc.perform(post("/api/offres/1/campaigns").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"2026-99-99\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("startDate"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("yyyy-MM-dd")));
    }

    @Test
    void preservesNotFoundBusinessMessage() throws Exception {
        when(profileService.findPublisherById(999L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/publishers/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Publisher not found"));
    }

    @Test
    void returnsDuplicateEmailCodeWithoutRepeatingTheAddress() throws Exception {
        when(profileService.createPublisher(any()))
                .thenThrow(new DuplicateEmailException());

        mvc.perform(post("/api/publishers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "email": "private@example.com",
                              "password": "TestPassword123!",
                              "firstName": "A",
                              "lastName": "B",
                              "niche": "TECH",
                              "country": "MA"
                            }
                            """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"))
                .andExpect(content().string(not(containsString("private@example.com"))));
    }

    @Test
    void preservesAllowHeaderForUnsupportedHttpMethod() throws Exception {
        mvc.perform(delete("/api/publishers"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void explainsUnsupportedContentType() throws Exception {
        mvc.perform(post("/api/publishers").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void doesNotMisclassifyProgrammingErrorsAsBadRequestsOrLeakTheirDetails() throws Exception {
        when(profileService.findAllPublishers()).thenThrow(new IllegalArgumentException("password=private-secret"));
        mvc.perform(get("/api/publishers"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.errorId").isNotEmpty())
                .andExpect(content().string(not(containsString("private-secret"))));
    }

    @Test
    void explainsForeignKeyConflictsWithoutExposingSql() throws Exception {
        when(profileService.findAllPublishers()).thenThrow(new org.springframework.dao.DataIntegrityViolationException(
                "private SQL details", new java.sql.SQLException("private SQL details", "23503")));
        mvc.perform(get("/api/publishers"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENCE_CONFLICT"))
                .andExpect(content().string(not(containsString("private SQL details"))));
    }

    @Test
    void distinguishesDatabaseUnavailabilityFromInvalidInput() throws Exception {
        when(profileService.findAllPublishers()).thenThrow(
                new org.springframework.dao.DataAccessResourceFailureException("private connection details"));
        mvc.perform(get("/api/publishers"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DATABASE_UNAVAILABLE"))
                .andExpect(content().string(not(containsString("private connection details"))));
    }

    @Test
    void explainsConcurrentUpdates() throws Exception {
        when(profileService.findAllPublishers()).thenThrow(
                new org.springframework.dao.CannotAcquireLockException("private lock details"));
        mvc.perform(get("/api/publishers"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"))
                .andExpect(content().string(not(containsString("private lock details"))));
    }
}
