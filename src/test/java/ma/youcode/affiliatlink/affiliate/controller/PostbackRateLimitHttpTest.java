package ma.youcode.affiliatlink.affiliate.controller;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import ma.youcode.affiliatlink.affiliate.config.AffiliateProperties;
import ma.youcode.affiliatlink.affiliate.TestFixtures.MutableClock;
import ma.youcode.affiliatlink.affiliate.dto.ConversionResponse;
import ma.youcode.affiliatlink.affiliate.entity.ConversionType;
import ma.youcode.affiliatlink.affiliate.security.*;
import ma.youcode.affiliatlink.affiliate.service.*;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.GlobalExceptionHandler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;
import java.util.UUID;

class PostbackRateLimitHttpTest {

    ConversionService conversions;
    CurrentActor user;
    MutableClock clock;
    MockMvc mvc;

    String body =
            "{\"clickId\":\"11111111-1111-4111-8111-111111111111\","
                    + "\"orderId\":\"CMD-1001\",\"type\":\"SALE\"}";

    @BeforeEach
    void setUp() {

        conversions = mock(ConversionService.class);
        user = mock(CurrentActor.class);
        clock = new MutableClock();

        when(user.requireAdvertiserProfileId())
                .thenReturn(15L);

        when(conversions.register(any()))
                .thenReturn(
                        new ConversionResult(
                                new ConversionResponse(
                                        1L,
                                        UUID.randomUUID(),
                                        15L,
                                        "CMD-1001",
                                        ConversionType.SALE,
                                        NOW),
                                false));

        AffiliateProperties properties = new AffiliateProperties(
                Duration.ofDays(30),
                Duration.ofMinutes(10),
                new AffiliateProperties.Postback(5)
        );

        PostbackRateLimiter rateLimiter =
                new PostbackRateLimiter(clock, properties);

        mvc = MockMvcBuilders
                .standaloneSetup(new PostbackController(conversions))
                .addInterceptors(
                        new PostbackRateLimitInterceptor(user, rateLimiter))
                .setControllerAdvice(
                        new GlobalExceptionHandler(),
                        new PostbackRateLimitAdvice())
                .build();
    }

    private void firstFive() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(
                            post("/api/v1/postbacks")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void sixthRequestIs429BeforeBodyValidationOrBusinessProcessing()
            throws Exception {

        firstFive();

        mvc.perform(
                        post("/api/v1/postbacks")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(content()
                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.instance").value("/api/v1/postbacks"));

        verify(conversions, times(5)).register(any());
    }

    @Test
    void otherAdvertiserIsNotBlocked() throws Exception {

        firstFive();

        when(user.requireAdvertiserProfileId())
                .thenReturn(99L);

        mvc.perform(
                        post("/api/v1/postbacks")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk());

        verify(conversions, times(6)).register(any());
    }

    @Test
    void nextMinuteAllowsRetryWithoutSleeping() throws Exception {

        firstFive();

        clock.advance(Duration.ofMinutes(1));

        mvc.perform(
                        post("/api/v1/postbacks")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk());
    }
}