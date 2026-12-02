package ma.youcode.affiliatlink.offer.controller;

import ma.youcode.affiliatlink.common.*;
import ma.youcode.affiliatlink.offer.dto.*;
import ma.youcode.affiliatlink.offer.entity.enums.*;
import ma.youcode.affiliatlink.offer.service.CampaignService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CampaignController.class)
class CampaignControllerIT {
    @Autowired private MockMvc mvc;
    @MockitoBean private CampaignService service;
    private static final String VALID = """
            {"name":"Campaign","startDate":"2027-01-01","endDate":"2027-02-01",
             "budget":100,"payoutModel":"CPC","payoutValue":1}
            """;

    @Test
    void shouldCreateCampaignAndReturnDraft() throws Exception {
        when(service.createCampaign(eq(1L), any())).thenReturn(response());
        mvc.perform(post("/api/offres/1/campaigns").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.offerId").value(1)).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.payoutModel").value("CPC")).andExpect(jsonPath("$.payoutValue").value(1));
    }

    @Test
    void shouldRejectInvalidRequestBeforeCallingService() throws Exception {
        mvc.perform(post("/api/offres/1/campaigns").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("Correct the fields listed in errors and try again."))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR")).andExpect(jsonPath("$.errors").isNotEmpty());
        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400ForInvalidDateOrderReportedByService() throws Exception {
        when(service.createCampaign(eq(1L), any())).thenThrow(new InvalidRequestException("endDate", "End date must be after start date"));
        mvc.perform(post("/api/offres/1/campaigns").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("Correct the fields listed in errors and try again."))
                .andExpect(jsonPath("$.errors[0].field").value("endDate"))
                .andExpect(jsonPath("$.errors[0].message").value("End date must be after start date"));
    }

    @Test
    void shouldReturn404ForUnknownOffer() throws Exception {
        when(service.createCampaign(eq(1L), any())).thenThrow(new ResourceNotFoundException("Offer not found"));
        mvc.perform(post("/api/offres/1/campaigns").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found")).andExpect(jsonPath("$.detail").value("Offer not found"))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldReturn409ForInvalidTransition() throws Exception {
        when(service.updateCampaignStatus(eq(2L), any())).thenThrow(new InvalidStatusTransitionException("Invalid campaign status transition from DRAFT to ENDED"));
        mvc.perform(patch("/api/campaigns/2/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ENDED\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Invalid campaign status transition from DRAFT to ENDED"))
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void shouldReturn404ForUnknownCampaign() throws Exception {
        when(service.updateCampaignStatus(eq(99L), any())).thenThrow(new ResourceNotFoundException("Campaign not found"));
        mvc.perform(patch("/api/campaigns/99/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found")).andExpect(jsonPath("$.detail").value("Campaign not found"));
    }

    @Test
    void shouldChangeStatusAndReturn204() throws Exception {
        mvc.perform(patch("/api/campaigns/2/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(service).updateCampaignStatus(2L, new UpdateCampaignStatusRequest(CampaignStatus.ACTIVE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":null}", "{\"status\":\"UNKNOWN\"}"})
    void shouldRejectMissingOrUnknownStatus(String body) throws Exception {
        mvc.perform(patch("/api/campaigns/2/status").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request")).andExpect(jsonPath("$.errors[0].field").value("status"));
        verifyNoInteractions(service);
    }

    @Test
    void shouldListCampaignsByRequestedStatus() throws Exception {
        when(service.getCampaignsByStatus(CampaignStatus.DRAFT)).thenReturn(List.of(response()));
        mvc.perform(get("/api/campaigns").param("status", "DRAFT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[0].status").value("DRAFT"));
    }

    private CampaignResponse response() {
        return new CampaignResponse(2L, "Campaign", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1),
                new BigDecimal("100"), PayoutModel.CPC, BigDecimal.ONE, CampaignStatus.DRAFT, 1L);
    }
}
