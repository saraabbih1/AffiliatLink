package ma.youcode.affiliatlink.profile.mapper;

import ma.youcode.affiliatlink.profile.dto.*;
import ma.youcode.affiliatlink.profile.entity.enums.*;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import static org.assertj.core.api.Assertions.*;

class ProfileMapperTest {
    private final ProfileMapper mapper = Mappers.getMapper(ProfileMapper.class);

    @Test
    void shouldMapPublisherAndPreservePendingDefault() {
        // Given
        PublisherCreateRequest request = new PublisherCreateRequest("publisher@test.com", "Sara", "Abbih",
                Niche.TECH, "Java developer", "Morocco");
        // When
        var publisher = mapper.toEntity(request);
        var response = mapper.toResponse(publisher);
        // Then
        assertThat(publisher.getStatus()).isEqualTo(ProfileStatus.PENDING);
        assertThat(response.email()).isEqualTo(request.email());
        assertThat(response.firstName()).isEqualTo(request.firstName());
        assertThat(response.lastName()).isEqualTo(request.lastName());
        assertThat(response.niche()).isEqualTo(request.niche());
        assertThat(response.bio()).isEqualTo(request.bio());
        assertThat(response.country()).isEqualTo(request.country());
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);
        assertThat(response.createdAt()).isEqualTo(publisher.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldMapAdvertiserAndPreservePendingDefault() {
        AdvertiserCreateRequest request = new AdvertiserCreateRequest("advertiser@test.com", "Company", "Tech", "https://example.com");
        var advertiser = mapper.toEntity(request);
        var response = mapper.toResponse(advertiser);
        assertThat(advertiser.getStatus()).isEqualTo(ProfileStatus.PENDING);
        assertThat(response.email()).isEqualTo(request.email());
        assertThat(response.companyName()).isEqualTo(request.companyName());
        assertThat(response.sector()).isEqualTo(request.sector());
        assertThat(response.website()).isEqualTo(request.website());
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);
        assertThat(response.createdAt()).isEqualTo(advertiser.getCreatedAt()).isNotNull();
    }
}
