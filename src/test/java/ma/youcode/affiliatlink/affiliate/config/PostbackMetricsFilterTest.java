package ma.youcode.affiliatlink.affiliate.config;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.*;

class PostbackMetricsFilterTest {
    @Test void eachAttemptHasExactlyOneSampleAndQuotaCounterHasNoTags() throws Exception {
        var registry = new SimpleMeterRegistry();
        try {
            var filter = new PostbackMetricsFilter(registry);
            for (int status : new int[]{201, 200, 400, 401, 403, 404, 429, 500}) {
                var request = new MockHttpServletRequest("POST", "/api/v1/postbacks");
                var response = new MockHttpServletResponse();
                filter.doFilter(request, response, (req, res) -> response.setStatus(status));
            }
            assertThat(registry.find("affiliate.postbacks").timers().stream().mapToLong(t -> t.count()).sum()).isEqualTo(8);
            assertThat(registry.get("affiliate.postbacks").tags("resultat", "accepte", "raison", "AUCUNE").timer().count()).isEqualTo(1);
            assertThat(registry.get("affiliate.postbacks").tags("resultat", "doublon", "raison", "AUCUNE").timer().count()).isEqualTo(1);
            assertThat(registry.get("affiliate.postbacks.limites").counter().count()).isEqualTo(1);
            assertThat(registry.get("affiliate.postbacks.limites").counter().getId().getTags()).isEmpty();
            assertThat(registry.find("affiliate.postbacks").tags("resultat", "refuse", "raison", "AUTRE_MARQUE").timer()).isNull();
        } finally { registry.close(); }
    }

    @Test void ignoresUntrustedReasonAndOtherRoutes() throws Exception {
        var registry = new SimpleMeterRegistry();
        try {
            var filter = new PostbackMetricsFilter(registry);
            var request = new MockHttpServletRequest("POST", "/api/v1/postbacks");
            request.setAttribute("affiliate.postback.reason", "private@example.test");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> response.setStatus(400));
            filter.doFilter(new MockHttpServletRequest("GET", "/api/offres"), new MockHttpServletResponse(), (req, res) -> {});
            assertThat(registry.getMeters()).hasSize(1);
            assertThat(registry.get("affiliate.postbacks").tag("raison", "AUCUNE").timer().count()).isEqualTo(1);
        } finally { registry.close(); }
    }
}
