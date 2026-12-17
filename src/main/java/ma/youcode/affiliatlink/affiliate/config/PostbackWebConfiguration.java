package ma.youcode.affiliatlink.affiliate.config;

import ma.youcode.affiliatlink.affiliate.security.PostbackRateLimitInterceptor;
import ma.youcode.affiliatlink.affiliate.security.PostbackRateLimiter;
import ma.youcode.affiliatlink.common.CurrentActor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.handler.MappedInterceptor;

@Configuration
public class PostbackWebConfiguration {
    @Bean
    public MappedInterceptor postbackRateLimitMapping(
            CurrentActor currentUser, PostbackRateLimiter limiter) {
        return new MappedInterceptor(
                new String[] {"/api/v1/postbacks"},
                new PostbackRateLimitInterceptor(currentUser, limiter));
    }
}
