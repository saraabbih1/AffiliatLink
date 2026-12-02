package ma.youcode.affiliatlink.profile.services;

import java.util.List;
import java.util.Optional;

import ma.youcode.affiliatlink.auth.AuthAccountService;
import ma.youcode.affiliatlink.common.DuplicateEmailException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.profile.ProfileSuspended;
import ma.youcode.affiliatlink.profile.dto.AdvertiserCreateRequest;
import ma.youcode.affiliatlink.profile.dto.AdvertiserResponse;
import ma.youcode.affiliatlink.profile.dto.PublisherCreateRequest;
import ma.youcode.affiliatlink.profile.dto.PublisherResponse;
import ma.youcode.affiliatlink.profile.entity.Advertiser;
import ma.youcode.affiliatlink.profile.entity.Publisher;
import ma.youcode.affiliatlink.profile.entity.enums.Niche;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.profile.mapper.ProfileMapper;
import ma.youcode.affiliatlink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    private static final String TEST_PASSWORD = "TestPassword123!";

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AuthAccountService authAccountService;

    @Spy
    private ProfileMapper profileMapper = Mappers.getMapper(ProfileMapper.class);

    @InjectMocks
    private ProfileService profileService;

    @Test
    void shouldCreatePublisherSuccessfully() {
        PublisherCreateRequest request = new PublisherCreateRequest(
                "publisher@test.com",
                TEST_PASSWORD,
                "Sarra",
                "Abbih",
                Niche.TECH,
                "Tech content creator",
                "Morocco"
        );

        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.empty());
        when(profileRepository.saveAndFlush(any(Publisher.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PublisherResponse response = profileService.createPublisher(request);

        assertThat(response.email()).isEqualTo("publisher@test.com");
        assertThat(response.firstName()).isEqualTo("Sarra");
        assertThat(response.lastName()).isEqualTo("Abbih");
        assertThat(response.niche()).isEqualTo(Niche.TECH);
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);

        verify(profileRepository).saveAndFlush(any(Publisher.class));
    }

    @Test
    void shouldRejectDuplicatePublisherEmail() {
        PublisherCreateRequest request = new PublisherCreateRequest(
                "publisher@test.com",
                TEST_PASSWORD,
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

        verify(profileRepository, never()).saveAndFlush(any(Publisher.class));
        verifyNoInteractions(authAccountService);
    }

    @Test
    void shouldFindPublisherById() {
        Long publisherId = 1L;
        Publisher publisher = new Publisher();
        publisher.setEmail("publisher@test.com");
        publisher.setFirstName("Sarra");
        publisher.setLastName("Abbih");

        when(profileRepository.findById(publisherId))
                .thenReturn(Optional.of(publisher));

        Optional<PublisherResponse> result = profileService.findPublisherById(publisherId);

        assertThat(result).isPresent();
        assertThat(result.get().email()).isEqualTo("publisher@test.com");
        assertThat(result.get().firstName()).isEqualTo("Sarra");

        verify(profileRepository).findById(publisherId);
    }

    @Test
    void shouldReturnEmptyWhenPublisherNotFound() {
        Long publisherId = 999L;
        when(profileRepository.findById(publisherId)).thenReturn(Optional.empty());

        Optional<PublisherResponse> result = profileService.findPublisherById(publisherId);

        assertThat(result).isEmpty();
        verify(profileRepository).findById(publisherId);
    }

    @Test
    void shouldFindAllPublishers() {
        Publisher publisher = new Publisher();
        publisher.setEmail("publisher@test.com");
        publisher.setFirstName("Sara");

        when(profileRepository.findPublishers()).thenReturn(List.of(publisher));

        List<PublisherResponse> result = profileService.findAllPublishers();

        assertThat(result)
                .extracting(PublisherResponse::email)
                .containsExactly("publisher@test.com");

        verify(profileRepository).findPublishers();
    }

    @Test
    void shouldCreateAdvertiserSuccessfully() {
        AdvertiserCreateRequest request = new AdvertiserCreateRequest(
                "advertiser@test.com",
                TEST_PASSWORD,
                "Tech Company",
                "Technology",
                "https://techcompany.com"
        );

        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.empty());
        when(profileRepository.saveAndFlush(any(Advertiser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AdvertiserResponse response = profileService.createAdvertiser(request);

        assertThat(response.email()).isEqualTo("advertiser@test.com");
        assertThat(response.companyName()).isEqualTo("Tech Company");
        assertThat(response.sector()).isEqualTo("Technology");
        assertThat(response.website()).isEqualTo("https://techcompany.com");
        assertThat(response.status()).isEqualTo(ProfileStatus.PENDING);

        verify(profileRepository).saveAndFlush(any(Advertiser.class));
    }

    @Test
    void shouldRejectDuplicateAdvertiserEmail() {
        AdvertiserCreateRequest request = new AdvertiserCreateRequest(
                "advertiser@test.com",
                TEST_PASSWORD,
                "Tech Company",
                "Technology",
                "https://techcompany.com"
        );

        when(profileRepository.findByEmail(request.email()))
                .thenReturn(Optional.of(new Advertiser()));

        assertThatThrownBy(() -> profileService.createAdvertiser(request))
                .isInstanceOf(DuplicateEmailException.class);

        verify(profileRepository, never()).saveAndFlush(any(Advertiser.class));
        verifyNoInteractions(authAccountService);
    }

    @Test
    void shouldFindAdvertiserById() {
        Long advertiserId = 1L;
        Advertiser advertiser = new Advertiser();
        advertiser.setEmail("advertiser@test.com");
        advertiser.setCompanyName("Tech Company");
        advertiser.setSector("Technology");
        advertiser.setWebsite("https://techcompany.com");

        when(profileRepository.findById(advertiserId))
                .thenReturn(Optional.of(advertiser));

        AdvertiserResponse response = profileService.findAdvertiserById(advertiserId);

        assertThat(response.email()).isEqualTo("advertiser@test.com");
        assertThat(response.companyName()).isEqualTo("Tech Company");
        assertThat(response.sector()).isEqualTo("Technology");
        assertThat(response.website()).isEqualTo("https://techcompany.com");

        verify(profileRepository).findById(advertiserId);
    }

    @Test
    void shouldThrowExceptionWhenAdvertiserNotFound() {
        Long advertiserId = 999L;
        when(profileRepository.findById(advertiserId)).thenReturn(Optional.empty());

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

        when(profileRepository.findById(profileId)).thenReturn(Optional.of(publisher));

        profileService.updateProfileStatus(profileId, ProfileStatus.SUSPENDED);

        assertThat(publisher.getStatus()).isEqualTo(ProfileStatus.SUSPENDED);
        verify(profileRepository).save(publisher);
        verify(eventPublisher).publishEvent(any(ProfileSuspended.class));
    }

    @Test
    void shouldNotPublishEventWhenProfileActivated() {
        Long profileId = 1L;
        Publisher publisher = new Publisher();

        when(profileRepository.findById(profileId)).thenReturn(Optional.of(publisher));

        profileService.updateProfileStatus(profileId, ProfileStatus.ACTIVE);

        assertThat(publisher.getStatus()).isEqualTo(ProfileStatus.ACTIVE);
        verify(profileRepository).save(publisher);
        verifyNoInteractions(eventPublisher);
    }
}