package ma.youcode.affiliatlink.affiliate.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class PostbackMetricsConfiguration {
    @Bean PostbackMetricsFilter postbackMetricsFilter(MeterRegistry registry) {
        return new PostbackMetricsFilter(registry);
    }
}
