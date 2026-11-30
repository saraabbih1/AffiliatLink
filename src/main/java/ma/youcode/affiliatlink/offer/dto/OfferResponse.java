
package ma.youcode.affiliatlink.offer.dto;

import java.util.List;

import java.time.LocalDateTime;
import java.util.Set;

public record OfferResponse(
        Long id,
        Long advertiserId,
        String title,
        String description,
        String landingUrl,
        String niche,
        LocalDateTime createdAt,
        Set<String> tags,
        List<CampaignResponse> campaigns
) {
    public OfferResponse(Long id, Long advertiserId, String title, String description,
                         String landingUrl, String niche, LocalDateTime createdAt, Set<String> tags) {
        this(id, advertiserId, title, description, landingUrl, niche, createdAt, tags, List.of());
    }
}
