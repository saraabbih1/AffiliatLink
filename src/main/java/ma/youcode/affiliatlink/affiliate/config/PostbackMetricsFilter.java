package ma.youcode.affiliatlink.affiliate.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

/** One timer sample per HTTP attempt, including validation, authentication and quota refusals. */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class PostbackMetricsFilter extends OncePerRequestFilter {
    private final MeterRegistry registry;
    public PostbackMetricsFilter(MeterRegistry registry) { this.registry = registry; }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) ||
                !request.getRequestURI().equals(request.getContextPath() + "/api/v1/postbacks");
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Timer.Sample sample = Timer.start(registry);
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        }
        finally {
            int status = completed ? response.getStatus() : 500;
            String result = status == 201 ? "accepte" : status == 200 ? "doublon" : "refuse";
            String reason = "AUCUNE";
            if ("refuse".equals(result)) {
                Object controlled = request.getAttribute("affiliate.postback.reason");
                if (controlled instanceof String value && java.util.Set.of(
                        "CLIC_INCONNU", "AUTRE_MARQUE", "FENETRE_DEPASSEE",
                        "TYPE_INCOMPATIBLE", "BUDGET_EPUISE").contains(value)) reason = value;
                else if (status == 404) reason = "CLIC_INCONNU";
                else if (status == 403) reason = "AUTRE_MARQUE";
            }
            sample.stop(registry.timer("affiliate.postbacks", "resultat", result, "raison", reason));
            if (status == 429) registry.counter("affiliate.postbacks.limites").increment();
        }
    }
}

