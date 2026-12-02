
package ma.youcode.affiliatlink.profile.services;

import ma.youcode.affiliatlink.profile.*;
import ma.youcode.affiliatlink.profile.dto.AdvertiserCreateRequest;
import ma.youcode.affiliatlink.profile.dto.AdvertiserResponse;
import ma.youcode.affiliatlink.profile.dto.PublisherCreateRequest;
import ma.youcode.affiliatlink.profile.dto.PublisherResponse;
import ma.youcode.affiliatlink.profile.repository.ProfileRepository;
import ma.youcode.affiliatlink.profile.mapper.ProfileMapper;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.util.Optional;
import java.util.List;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.profile.entity.Advertiser;
import ma.youcode.affiliatlink.common.DuplicateEmailException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import ma.youcode.affiliatlink.profile.entity.Publisher;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import ma.youcode.affiliatlink.profile.entity.enums.Niche;
import org.junit.jupiter.api.Test;
@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private ProfileMapper profileMapper;

    @InjectMocks
    private ProfileService profileService;
    @Test
    void shouldCreatePublisherSuccessfully() {


        PublisherCreateRequest request = new PublisherCreateRequest(
                "publisher@test.com",
                "Sarra",
                "Abbih",
                Niche.TECH,
                "Tech content creator",
                "Morocco"
        );
        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.empty());
        Publisher publisher = new Publisher();
        PublisherResponse expected = new PublisherResponse(1L, request.email(), ProfileStatus.PENDING,
                publisher.getCreatedAt(), request.firstName(), request.lastName(), request.niche(), request.bio(), request.country());
        when(profileMapper.toEntity(request)).thenReturn(publisher);
        when(profileMapper.toResponse(publisher)).thenReturn(expected);
        when(profileRepository.saveAndFlush(any(Publisher.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        PublisherResponse response = profileService.createPublisher(request);

        assertThat(response.email()).isEqualTo("publisher@test.com");
        assertThat(response.firstName()).isEqualTo("Sarra");
        assertThat(response.lastName()).isEqualTo("Abbih");
        assertThat(response.niche()).isEqualTo(Niche.TECH);
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);

        verify(profileRepository).saveAndFlush(publisher);
    }
    @Test
    void shouldRejectDuplicatePublisherEmail() {

        PublisherCreateRequest request = new PublisherCreateRequest(
                "publisher@test.com",
                "Sarra",
                "Abbih",
                Niche.TECH,
                "Tech content creator",
                "Morocco"
        );

        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.of(new Publisher()));

        assertThatThrownBy(() -> profileService.createPublisher(request))
                .isInstanceOf(DuplicateEmailException.class);

        verify(profileRepository, never()).save(any(Publisher.class));
        verify(profileRepository, never()).saveAndFlush(any());
        org.mockito.Mockito.verifyNoInteractions(profileMapper);
    }
    @Test
    void shouldFindPublisherById() {

        Long publisherId = 1L;

        Publisher publisher = new Publisher();
        publisher.setEmail("publisher@test.com");
        publisher.setFirstName("Sarra");
        publisher.setLastName("Abbih");

        when(profileMapper.toResponse(publisher)).thenReturn(new PublisherResponse(publisherId,
                publisher.getEmail(), publisher.getStatus(), publisher.getCreatedAt(), publisher.getFirstName(),
                publisher.getLastName(), Niche.TECH, null, "Morocco"));

        when(profileRepository.findById(publisherId))
                .thenReturn(Optional.of(publisher));

        Optional<PublisherResponse> result =
                profileService.findPublisherById(publisherId);

        assertThat(result).isPresent();
        assertThat(result.get().email()).isEqualTo("publisher@test.com");
        assertThat(result.get().firstName()).isEqualTo("Sarra");

        verify(profileRepository).findById(publisherId);
    }

    @Test
    void shouldReturnEmptyWhenPublisherNotFound() {

        Long publisherId = 999L;

        when(profileRepository.findById(publisherId))
                .thenReturn(Optional.empty());

        Optional<PublisherResponse> result =
                profileService.findPublisherById(publisherId);

        assertThat(result).isEmpty();

        verify(profileRepository).findById(publisherId);
    }

    @Test
    void shouldFindAllPublishers() {

        Publisher publisher = new Publisher();
        publisher.setEmail("publisher@test.com");
        publisher.setFirstName("Sara");

        Advertiser advertiser = new Advertiser();
        advertiser.setEmail("advertiser@test.com");

        when(profileRepository.findPublishers()).thenReturn(List.of(publisher));
        when(profileMapper.toResponse(publisher)).thenReturn(new PublisherResponse(1L,
                publisher.getEmail(), publisher.getStatus(), publisher.getCreatedAt(), publisher.getFirstName(),
                null, Niche.TECH, null, "Morocco"));

        List<PublisherResponse> result =
                profileService.findAllPublishers();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).email())
                .isEqualTo("publisher@test.com");

        verify(profileRepository).findPublishers();
    }

    @Test
    void shouldCreateAdvertiserSuccessfully() {


        AdvertiserCreateRequest request = new AdvertiserCreateRequest(
                "advertiser@test.com",
                "Tech Company",
                "Technology",
                "https://techcompany.com"
        );

        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.empty());

        Advertiser advertiser = new Advertiser();
        when(profileMapper.toEntity(request)).thenReturn(advertiser);
        when(profileMapper.toResponse(advertiser)).thenReturn(new AdvertiserResponse(1L, request.email(),
                ProfileStatus.PENDING, advertiser.getCreatedAt(), request.companyName(), request.sector(), request.website()));
        when(profileRepository.saveAndFlush(any(Advertiser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AdvertiserResponse response =
                profileService.createAdvertiser(request);

        assertThat(response.email()).isEqualTo("advertiser@test.com");
        assertThat(response.companyName()).isEqualTo("Tech Company");
        assertThat(response.sector()).isEqualTo("Technology");
        assertThat(response.website()).isEqualTo("https://techcompany.com");
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);

        verify(profileRepository).saveAndFlush(advertiser);
    }

    @Test
    void shouldRejectDuplicateAdvertiserEmail() {

        AdvertiserCreateRequest request = new AdvertiserCreateRequest(
                "advertiser@test.com",
                "Tech Company",
                "Technology",
                "https://techcompany.com"
        );

        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.of(new Advertiser()));

        assertThatThrownBy(() -> profileService.createAdvertiser(request))
                .isInstanceOf(DuplicateEmailException.class);

        verify(profileRepository, never()).save(any(Advertiser.class));
        verify(profileRepository, never()).saveAndFlush(any());
        org.mockito.Mockito.verifyNoInteractions(profileMapper);
    }

    @Test
    void shouldFindAdvertiserById() {

        Long advertiserId = 1L;

        Advertiser advertiser = new Advertiser();
        advertiser.setEmail("advertiser@test.com");
        advertiser.setCompanyName("Tech Company");
        advertiser.setSector("Technology");
        advertiser.setWebsite("https://techcompany.com");

        when(profileMapper.toResponse(advertiser)).thenReturn(new AdvertiserResponse(advertiserId,
                advertiser.getEmail(), advertiser.getStatus(), advertiser.getCreatedAt(), advertiser.getCompanyName(),
                advertiser.getSector(), advertiser.getWebsite()));

        when(profileRepository.findById(advertiserId))
                .thenReturn(Optional.of(advertiser));

        AdvertiserResponse response =
                profileService.findAdvertiserById(advertiserId);

        assertThat(response.email()).isEqualTo("advertiser@test.com");
        assertThat(response.companyName()).isEqualTo("Tech Company");
        assertThat(response.sector()).isEqualTo("Technology");
        assertThat(response.website()).isEqualTo("https://techcompany.com");

        verify(profileRepository).findById(advertiserId);
    }


    @Test
    void shouldThrowExceptionWhenAdvertiserNotFound() {

        Long advertiserId = 999L;

        when(profileRepository.findById(advertiserId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.findAdvertiserById(advertiserId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Advertiser not found");

        verify(profileRepository).findById(advertiserId);
    }

    @Test
    void shouldPublishEventWhenProfileSuspended() {


        Long profileId = 1L;

        Publisher publisher = new Publisher();
        publisher.changeStatus(ProfileStatus.ACTIVE);

        when(profileRepository.findById(profileId))
                .thenReturn(Optional.of(publisher));


        profileService.updateProfileStatus(
                profileId, ProfileStatus.SUSPENDED
        );


        assertThat(publisher.getStatus())
                .isEqualTo(ProfileStatus.SUSPENDED);

        verify(profileRepository).save(publisher);
        verify(eventPublisher).publishEvent(
                any(ProfileSuspended.class)
        );
    }

    @Test
    void shouldNotPublishEventWhenProfileActivated() {

        Long profileId = 1L;

        Publisher publisher = new Publisher();

        when(profileRepository.findById(profileId))
                .thenReturn(Optional.of(publisher));

        profileService.updateProfileStatus(
                profileId, ProfileStatus.ACTIVE
        );


        assertThat(publisher.getStatus())
                .isEqualTo(ProfileStatus.ACTIVE);

        verify(profileRepository).save(publisher);
        verify(eventPublisher, never()).publishEvent(any());
    }


    @Test
    void shouldFindAllAdvertisers() {
        // Given
        Advertiser advertiser = new Advertiser();
        AdvertiserResponse response = new AdvertiserResponse(1L, "company@test.com", ProfileStatus.PENDING,
                advertiser.getCreatedAt(), "Company", "Tech", null);
        when(profileRepository.findAdvertisers()).thenReturn(List.of(advertiser));
        when(profileMapper.toResponse(advertiser)).thenReturn(response);
        // When / Then
        assertThat(profileService.findAllAdvertisers()).containsExactly(response);
        verify(profileRepository).findAdvertisers();
    }

    @Test
    void shouldRejectStatusUpdateForUnknownProfileWithoutPublishingEvent() {
        when(profileRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> profileService.updateProfileStatus(99L, ProfileStatus.ACTIVE))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Profile not found");
        verify(profileRepository, never()).save(any());
        org.mockito.Mockito.verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldRejectInvalidStatusUpdateWithoutSavingOrPublishingEvent() {
        Publisher publisher = new Publisher();
        when(profileRepository.findById(1L)).thenReturn(Optional.of(publisher));
        assertThatThrownBy(() -> profileService.updateProfileStatus(1L, ProfileStatus.SUSPENDED))
                .isInstanceOf(ma.youcode.affiliatlink.common.InvalidStatusTransitionException.class);
        verify(profileRepository, never()).save(any());
        org.mockito.Mockito.verifyNoInteractions(eventPublisher);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(ProfileStatus.class)
    void shouldRequireAnActiveAdvertiser(ProfileStatus status) {
        Advertiser advertiser = new Advertiser();
        if (status != ProfileStatus.PENDING) advertiser.changeStatus(ProfileStatus.ACTIVE);
        if (status == ProfileStatus.SUSPENDED) advertiser.changeStatus(ProfileStatus.SUSPENDED);
        when(profileRepository.findById(1L)).thenReturn(Optional.of(advertiser));
        assertThat(profileService.advertiserExists(1L)).isTrue();
        assertThat(profileService.isAdvertiserActive(1L)).isEqualTo(status == ProfileStatus.ACTIVE);
        if (status == ProfileStatus.ACTIVE) {
            org.assertj.core.api.Assertions.assertThatCode(() -> profileService.requireActiveAdvertiser(1L))
                    .doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> profileService.requireActiveAdvertiser(1L))
                    .isInstanceOf(ma.youcode.affiliatlink.common.BusinessRuleException.class);
        }
    }

    @Test
    void shouldNotTreatPublisherAsAdvertiser() {
        when(profileRepository.findById(1L)).thenReturn(Optional.of(new Publisher()));
        assertThat(profileService.advertiserExists(1L)).isFalse();
        assertThat(profileService.isAdvertiserActive(1L)).isFalse();
        assertThatThrownBy(() -> profileService.requireActiveAdvertiser(1L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldFindOnlyActivePublisherEmails() {
        when(profileRepository.findPublisherEmailsByStatus(ProfileStatus.ACTIVE)).thenReturn(List.of("active@test.com"));
        assertThat(profileService.findActivePublisherEmails()).containsExactly("active@test.com");
    }
}
