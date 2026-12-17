package ma.youcode.affiliatlink.affiliate.mapper;

import ma.youcode.affiliatlink.affiliate.dto.ConversionResponse;
import ma.youcode.affiliatlink.affiliate.entity.Conversion;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ConversionMapper {

    @Mapping(target = "clickId", source = "click.id")
    ConversionResponse toResponse(Conversion conversion);
}
