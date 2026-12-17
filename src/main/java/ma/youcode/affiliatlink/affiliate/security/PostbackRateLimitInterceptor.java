package ma.youcode.affiliatlink.affiliate.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import ma.youcode.affiliatlink.common.CurrentActor;

import org.springframework.web.servlet.HandlerInterceptor;

public class PostbackRateLimitInterceptor implements HandlerInterceptor {
    private final CurrentActor currentUser;
    private final PostbackRateLimiter limiter;

    public PostbackRateLimitInterceptor(CurrentActor currentUser, PostbackRateLimiter limiter) {
        this.currentUser = currentUser;
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("POST".equals(request.getMethod())) {
            limiter.check(currentUser.requireAdvertiserProfileId());
        }
        return true;
    }
}
