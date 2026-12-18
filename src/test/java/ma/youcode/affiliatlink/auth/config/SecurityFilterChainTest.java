package ma.youcode.affiliatlink.auth.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@WebMvcTest(controllers = SecurityFilterChainTest.Probe.class)
@Import({
    SecurityConfig.class,
    SecurityFilterChainTest.WebSecurity.class,
    SecurityFilterChainTest.Probe.class
})
class SecurityFilterChainTest {
    @org.springframework.boot.test.context.TestConfiguration
    @org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
    static class WebSecurity {}

    @Autowired MockMvc mvc;
    @Autowired FilterChainProxy chain;
    @MockitoBean JwtDecoder decoder;

    @Test
    void absentAccessIs401BeforeDecoderOrController() throws Exception {
        mvc.perform(request(HttpMethod.GET, "/api/offres")).andExpect(status().isUnauthorized());
        verifyNoInteractions(decoder);
    }

    @ParameterizedTest
    @CsvSource({
        "PUBLISHER,GET,/api/offres,200",
        "ADVERTISER,GET,/api/offres,200",
        "ADMIN,GET,/api/offres,200",
        "PUBLISHER,GET,/api/publishers,403",
        "ADVERTISER,GET,/api/publishers,403",
        "ADMIN,GET,/api/publishers,200",
        "ADVERTISER,POST,/api/offres,200",
        "PUBLISHER,POST,/api/offres,403",
        "ADMIN,POST,/api/offres,403",
        "ADVERTISER,PUT,/api/offres/7,200",
        "PUBLISHER,PUT,/api/offres/7,403",
        "ADMIN,PUT,/api/offres/7,403",
        "ADVERTISER,POST,/api/offres/7/campaigns,200",
        "PUBLISHER,POST,/api/offres/7/campaigns,403",
        "ADMIN,POST,/api/offres/7/campaigns,403",
        "ADMIN,PATCH,/api/admin/profiles/7/status,200",
        "PUBLISHER,PATCH,/api/admin/profiles/7/status,403",
        "ADVERTISER,PATCH,/api/admin/profiles/7/status,403",
        "ADVERTISER,PATCH,/api/campaigns/7/status,200",
        "PUBLISHER,PATCH,/api/campaigns/7/status,403",
        "ADMIN,PATCH,/api/campaigns/7/status,403",
        "ADMIN,GET,/api/not-declared,403"
    })
    void routeRulesAllowOnlyTheDeclaredRoles(String role, String method, String path, int expected)
            throws Exception {
        var jwt =
                Jwt.withTokenValue(UUID.randomUUID().toString())
                        .header("alg", "HS256")
                        .subject("42")
                        .claim("role", role)
                        .build();
        when(decoder.decode(anyString())).thenReturn(jwt);
        mvc.perform(
                        request(HttpMethod.valueOf(method), path)
                                .header("Authorization", "Bearer " + UUID.randomUUID()))
                .andExpect(status().is(expected));
    }

    @Test
    void jwtFilterPrecedesAuthorizationAndUnusedLoginFiltersAreAbsent() throws Exception {
        var names =
                chain.getFilterChains().get(0).getFilters().stream()
                        .map(f -> f.getClass().getSimpleName())
                        .toList();
        Files.writeString(
                Path.of("target/security-filter-chain.txt"),
                String.join(System.lineSeparator(), names));
        assertThat(names)
                .containsSubsequence(
                        "SecurityContextHolderFilter",
                        "BearerTokenAuthenticationFilter",
                        "AnonymousAuthenticationFilter",
                        "ExceptionTranslationFilter",
                        "AuthorizationFilter");
        assertThat(names)
                .doesNotContain(
                        "BasicAuthenticationFilter",
                        "UsernamePasswordAuthenticationFilter",
                        "LogoutFilter",
                        "CsrfFilter");
    }

    @RestController
    static class Probe {
        @RequestMapping("/**")
        String reached() {
            return "reached";
        }
    }
}
