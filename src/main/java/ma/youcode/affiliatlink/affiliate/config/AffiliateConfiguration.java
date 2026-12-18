package ma.youcode.affiliatlink.affiliate.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class AffiliateConfiguration {
    @Bean
    public Clock affiliateClock() {
        return Clock.systemUTC();
    }
}
