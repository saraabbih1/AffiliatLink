package ma.youcode.affiliatlink.profile.mapper;

import ma.youcode.affiliatlink.profile.dto.*;
import ma.youcode.affiliatlink.profile.entity.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ProfileMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    Publisher toEntity(PublisherCreateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    Advertiser toEntity(AdvertiserCreateRequest request);

    PublisherResponse toResponse(Publisher publisher);
    AdvertiserResponse toResponse(Advertiser advertiser);
}
