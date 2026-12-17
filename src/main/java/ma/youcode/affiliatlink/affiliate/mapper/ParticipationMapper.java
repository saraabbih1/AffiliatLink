package ma.youcode.affiliatlink.affiliate.mapper;

import ma.youcode.affiliatlink.affiliate.dto.ParticipationResponse;
import ma.youcode.affiliatlink.affiliate.entity.Participation;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ParticipationMapper {

    @Mapping(target = "affiliateLink", source = "affiliateLink")
    ParticipationResponse toResponse(Participation participation, String affiliateLink);
}
