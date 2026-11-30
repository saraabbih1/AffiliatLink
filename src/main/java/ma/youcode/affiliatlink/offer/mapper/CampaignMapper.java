
package ma.youcode.affiliatlink.offer.mapper;

import ma.youcode.affiliatlink.common.InvalidRequestException;

import ma.youcode.affiliatlink.offer.CampaignView;
import ma.youcode.affiliatlink.offer.entity.enums.PayoutModel;
import java.util.Locale;
import ma.youcode.affiliatlink.offer.dto.CampaignResponse;
import ma.youcode.affiliatlink.offer.dto.CreateCampaignRequest;
import ma.youcode.affiliatlink.offer.entity.Campaign;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CampaignMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "offer", ignore = true)
    @Mapping(target = "offerId", source = "offerId")
    Campaign toEntity(CreateCampaignRequest request, Long offerId);

    CampaignResponse toResponse(Campaign campaign);

    @Mapping(target = "advertiserId", source = "offer.advertiserId")
    CampaignView toView(Campaign campaign);

    default PayoutModel toPayoutModel(String value) {
        if (value == null) throw new InvalidRequestException("payoutModel", "Payout model is required");
        try {
            return PayoutModel.valueOf(
                    value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException("payoutModel", "Allowed payout models: CPC, CPL, CPA_FIXED, CPA_PERCENT");
        }
    }
}
