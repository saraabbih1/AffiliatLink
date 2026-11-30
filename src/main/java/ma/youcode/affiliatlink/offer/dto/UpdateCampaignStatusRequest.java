package ma.youcode.affiliatlink.offer.dto;

import jakarta.validation.constraints.NotNull;

import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;

public record UpdateCampaignStatusRequest(@NotNull CampaignStatus status) {
}
