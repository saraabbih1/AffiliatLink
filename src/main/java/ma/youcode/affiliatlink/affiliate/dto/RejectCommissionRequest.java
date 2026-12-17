package ma.youcode.affiliatlink.affiliate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectCommissionRequest(@NotBlank @Size(max = 500) String reason) {}
