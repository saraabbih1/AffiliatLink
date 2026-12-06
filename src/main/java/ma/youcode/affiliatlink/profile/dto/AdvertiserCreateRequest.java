
package ma.youcode.affiliatlink.profile.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record AdvertiserCreateRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8) String password,
        @NotBlank @Size(max = 150) String companyName,
        @NotBlank @Size(max = 100) String sector,
        @URL @Size(max = 255) String website
) {
    @Override
    public String toString() {
        return "AdvertiserCreateRequest[REDACTED]";
    }
}
