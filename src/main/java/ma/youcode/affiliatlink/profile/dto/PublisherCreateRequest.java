package ma.youcode.affiliatlink.profile.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import ma.youcode.affiliatlink.profile.entity.enums.Niche;

public record PublisherCreateRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8) String password,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotNull Niche niche,
        @Size(max = 1000) String bio,
        @NotBlank @Size(max = 100) String country
) {
    @Override
    public String toString() {
        return "PublisherCreateRequest[REDACTED]";
    }
}
