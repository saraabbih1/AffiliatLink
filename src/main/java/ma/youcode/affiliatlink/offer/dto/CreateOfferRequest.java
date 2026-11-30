
package ma.youcode.affiliatlink.offer.dto;

import org.hibernate.validator.constraints.URL;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record CreateOfferRequest(
        @NotNull @Positive Long advertiserId,

        @NotBlank @Size(max = 150)
        String title,

        String description,

        @NotBlank @Size(max = 2048) @URL
        String landingUrl,

        @NotBlank @Size(max = 100)
        String niche,

        Set<@NotBlank @Size(max = 50) String> tags
) {
}
