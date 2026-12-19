package ma.youcode.affiliatlink.affiliate.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AffiliateProperties.class)
public class AffiliateConfiguration {

    @Bean
    public Clock affiliateClock() {
        return Clock.systemUTC();
    }
}