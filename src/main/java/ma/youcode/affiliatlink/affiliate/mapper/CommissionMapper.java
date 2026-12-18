package ma.youcode.affiliatlink.affiliate.mapper;

import ma.youcode.affiliatlink.affiliate.dto.CommissionResponse;
import ma.youcode.affiliatlink.affiliate.entity.Commission;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface CommissionMapper {

    @Mapping(target = "clickId", source = "click.id")
    @Mapping(target = "conversionId", source = "conversion.id")
    @Mapping(target = "campaignId", source = "click.participation.campaignId")
    @Mapping(target = "publisherId", source = "click.participation.publisherId")
    CommissionResponse toResponse(Commission commission);
}
