package ma.youcode.affiliatlink.offer.controller;

import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.offer.dto.*;
import ma.youcode.affiliatlink.offer.service.OfferService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.*;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDateTime;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OfferController.class)
class OfferControllerIT {
    @Autowired private MockMvc mvc;
    @MockitoBean private OfferService service;
    private static final String VALID = """
            {"advertiserId":7,"title":"Java","description":"Course","landingUrl":"https://example.com",
             "niche":"TECH","tags":["java"]}
            """;

    @Test
    void shouldCreateOfferAndReturnItsContent() throws Exception {
        when(service.create(any())).thenReturn(response());
        mvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.advertiserId").value(7)).andExpect(jsonPath("$.title").value("Java"))
                .andExpect(jsonPath("$.tags[0]").value("java"));
    }

    @Test
    void shouldRejectInvalidOfferBeforeCallingService() throws Exception {
        mvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"advertiserId\":0,\"title\":\"\",\"landingUrl\":\"bad\",\"niche\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("Correct the fields listed in errors and try again."))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.instance").value("/api/offres"))
                .andExpect(jsonPath("$.errors").isNotEmpty());
        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn404ForUnknownAdvertiser() throws Exception {
        when(service.create(any())).thenThrow(new ResourceNotFoundException("Advertiser not found"));
        mvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Advertiser not found"))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldReturn409ForInactiveAdvertiser() throws Exception {
        when(service.create(any())).thenThrow(new BusinessRuleException("Advertiser is not active"));
        mvc.perform(post("/api/offres").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Advertiser is not active"))
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void shouldReturnOfferById() throws Exception {
        when(service.getById(1L)).thenReturn(response());
        mvc.perform(get("/api/offres/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.title").value("Java"));
    }

    @Test
    void shouldReturn404ForUnknownOffer() throws Exception {
        when(service.getById(99L)).thenThrow(new ResourceNotFoundException("Offer not found with id: 99"));
        mvc.perform(get("/api/offres/99")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404)).andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Offer not found with id: 99"));
    }

    @Test
    void shouldUpdateOffer() throws Exception {
        when(service.update(eq(1L), any())).thenReturn(response());
        mvc.perform(put("/api/offres/1").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Java"));
        verify(service).update(eq(1L), any(UpdateOfferRequest.class));
    }

    @Test
    void shouldPassEverySearchCriterionAndPaginationToService() throws Exception {
        PageRequest page = PageRequest.of(1, 2, Sort.by("title").ascending());
        when(service.getAllOffers(7L, "TECH", "java", "course", page))
                .thenReturn(new PageImpl<>(List.of(response()), page, 3));
        mvc.perform(get("/api/offres").param("advertiserId", "7").param("niche", "TECH")
                        .param("tag", "java").param("keyword", "course").param("page", "1")
                        .param("size", "2").param("sort", "title,asc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.number").value(1));
        verify(service).getAllOffers(7L, "TECH", "java", "course", page);
    }

    @Test
    void shouldUseDefaultSearchAndDescendingCreationSort() throws Exception {
        PageRequest page = PageRequest.of(0, 10, Sort.by("createdAt").descending());
        when(service.getAllOffers(null, null, null, null, page)).thenReturn(Page.empty(page));
        mvc.perform(get("/api/offres")).andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        verify(service).getAllOffers(null, null, null, null, page);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=201", "sort=unknown,asc", "sort=title,wrong", "sort=title,asc,extra"})
    void shouldRejectInvalidPaginationAndSort(String query) throws Exception {
        mvc.perform(get("/api/offres?" + query)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400)).andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR")).andExpect(jsonPath("$.errors").isNotEmpty());
        verifyNoInteractions(service);
    }

    private OfferResponse response() {
        return new OfferResponse(1L, 7L, "Java", "Course", "https://example.com", "TECH",
                LocalDateTime.of(2026, 12, 2, 12, 0), Set.of("java"));
    }
}
