package ma.youcode.affiliatlink.affiliate.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "affiliatlink.affiliate")
public record AffiliateProperties(

        @NotNull Duration attributionWindow,

        @NotNull Duration dedupWindow,

        @Valid @NotNull Postback postback

) {

    public AffiliateProperties {

        if (attributionWindow == null
                || attributionWindow.isZero()
                || attributionWindow.isNegative()) {

            throw new IllegalArgumentException(
                    "Attribution window must be positive");
        }

        if (dedupWindow == null
                || dedupWindow.isZero()
                || dedupWindow.isNegative()) {

            throw new IllegalArgumentException(
                    "Dedup window must be positive");
        }

        if (postback == null) {
            throw new IllegalArgumentException(
                    "Postback configuration is required");
        }
    }

    public record Postback(
            @Positive int maxPerMinute
    ) {

        public Postback {
            if (maxPerMinute < 1) {
                throw new IllegalArgumentException(
                        "Postback limit must be positive");
            }
        }
    }
}