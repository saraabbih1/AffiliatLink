package ma.youcode.affiliatlink.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder)
            throws Exception {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");

        var authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setJwtGrantedAuthoritiesConverter(authorities);

        AuthenticationEntryPoint unauthorized =
                (request, response, exception) -> {
                    response.setStatus(401);
                    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                    response.getWriter()
                            .write(
                                    """
                                    {
                                      "type": "about:blank",
                                      "status": 401,
                                      "title": "Unauthorized",
                                      "detail": "A valid access token is required."
                                    }
                                    """);
                };

        AccessDeniedHandler forbidden =
                (request, response, exception) -> {
                    response.setStatus(403);
                    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                    response.getWriter()
                            .write(
                                    """
{
  "type": "about:blank",
  "status": 403,
  "title": "Forbidden",
  "detail": "You do not have permission to access this resource."
}
""");
                };

        return http.requestCache(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(HttpMethod.GET,
                                                "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")
                                        .permitAll()
                                        .requestMatchers("/actuator", "/actuator/**").hasRole("ADMIN")
                                        .requestMatchers(
                                                HttpMethod.PATCH,
                                                "/api/campaigns/{campaignId}/status")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/publishers/me/performances",
                                                "/api/v1/publishers/me/commissions")
                                        .hasRole("PUBLISHER")
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/advertisers/me/performances",
                                                "/api/v1/advertisers/me/campaigns/{campaignId}/performances",
                                                "/api/v1/advertisers/me/campaigns/{campaignId}/commissions")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(
                                                HttpMethod.PATCH,
                                                "/api/v1/commissions/{commissionId}",
                                                "/api/v1/commissions/{commissionId}/validate",
                                                "/api/v1/commissions/{commissionId}/reject")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(HttpMethod.POST, "/api/v1/postbacks")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(HttpMethod.GET, "/r/{code}")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/campaigns/{campaignId}/participations")
                                        .hasRole("PUBLISHER")
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/auth/login",
                                                "/api/auth/refresh",
                                                "/api/auth/logout",
                                                "/api/publishers",
                                                "/api/advertisers")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.PATCH, "/api/admin/profiles/{id}/status")
                                        .hasRole("ADMIN")
                                        .requestMatchers(HttpMethod.POST, "/api/offres")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(
                                                HttpMethod.POST, "/api/offres/{offerId}/campaigns")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(HttpMethod.PUT, "/api/offres/{id}")
                                        .hasRole("ADVERTISER")
                                        .requestMatchers(
                                                HttpMethod.GET, "/api/offres", "/api/offres/{id}")
                                        .hasAnyRole("PUBLISHER", "ADVERTISER", "ADMIN")
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/publishers",
                                                "/api/publishers/{id}",
                                                "/api/advertisers",
                                                "/api/advertisers/{id}",
                                                "/api/campaigns")
                                        .hasRole("ADMIN")
                                        .anyRequest()
                                        .denyAll())
                .exceptionHandling(
                        errors ->
                                errors.authenticationEntryPoint(unauthorized)
                                        .accessDeniedHandler(forbidden))
                .oauth2ResourceServer(
                        oauth2 ->
                                oauth2.authenticationEntryPoint(unauthorized)
                                        .accessDeniedHandler(forbidden)
                                        .jwt(
                                                jwt ->
                                                        jwt.decoder(jwtDecoder)
                                                                .jwtAuthenticationConverter(
                                                                        authenticationConverter)))
                .build();
    }
}
