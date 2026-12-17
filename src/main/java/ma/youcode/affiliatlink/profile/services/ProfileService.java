package ma.youcode.affiliatlink.profile.services;

import java.util.List;
import java.util.Optional;
import ma.youcode.affiliatlink.auth.LoginProfileStatus;
import ma.youcode.affiliatlink.auth.AuthAccountService;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.DuplicateEmailException;
import ma.youcode.affiliatlink.common.InvalidStatusTransitionException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.profile.ProfileApi;
import ma.youcode.affiliatlink.profile.ProfileSuspended;
import ma.youcode.affiliatlink.profile.dto.AdvertiserCreateRequest;
import ma.youcode.affiliatlink.profile.dto.AdvertiserResponse;
import ma.youcode.affiliatlink.profile.dto.PublisherCreateRequest;
import ma.youcode.affiliatlink.profile.dto.PublisherResponse;
import ma.youcode.affiliatlink.profile.entity.Advertiser;
import ma.youcode.affiliatlink.profile.entity.Profile;
import ma.youcode.affiliatlink.profile.entity.Publisher;
import ma.youcode.affiliatlink.profile.entity.enums.ProfileStatus;
import ma.youcode.affiliatlink.profile.mapper.ProfileMapper;
import ma.youcode.affiliatlink.profile.repository.ProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProfileService implements ProfileApi, LoginProfileStatus {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);

    private final ProfileRepository profileRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ProfileMapper profileMapper;
    private final AuthAccountService authAccountService;

    public ProfileService(ProfileRepository profileRepository,
                          ApplicationEventPublisher eventPublisher,
                          ProfileMapper profileMapper,
                          AuthAccountService authAccountService) {
        this.profileRepository = profileRepository;
        this.eventPublisher = eventPublisher;
        this.profileMapper = profileMapper;
        this.authAccountService = authAccountService;
    }

    public Optional<PublisherResponse> findPublisherById(Long id) {
        log.debug("Fetching publisher ID: {}", id);
        return profileRepository.findById(id)
                .filter(Publisher.class::isInstance)
                .map(Publisher.class::cast)
                .map(profileMapper::toResponse);
    }

    @Transactional
    public PublisherResponse createPublisher(PublisherCreateRequest request) {
        ensureUniqueEmail(request.email());

        Publisher saved = profileRepository.saveAndFlush(profileMapper.toEntity(request));
        authAccountService.createPublisherAccount(
                saved.getId(), saved.getEmail(), request.password());

        log.info("Publisher created with ID: {}", saved.getId());
        return profileMapper.toResponse(saved);
    }

    public List<PublisherResponse> findAllPublishers() {
        return profileRepository.findPublishers().stream()
                .map(profileMapper::toResponse)
                .toList();
    }

    @Transactional
    public AdvertiserResponse createAdvertiser(AdvertiserCreateRequest request) {
        ensureUniqueEmail(request.email());

        Advertiser saved = profileRepository.saveAndFlush(profileMapper.toEntity(request));
        authAccountService.createAdvertiserAccount(
                saved.getId(), saved.getEmail(), request.password());

        log.info("Advertiser created with ID: {}", saved.getId());
        return profileMapper.toResponse(saved);
    }

    public AdvertiserResponse findAdvertiserById(Long id) {
        return profileMapper.toResponse(findAdvertiser(id));
    }

    public List<AdvertiserResponse> findAllAdvertisers() {
        return profileRepository.findAdvertisers().stream()
                .map(profileMapper::toResponse)
                .toList();
    }

    @Transactional
    public void updateProfileStatus(Long id, ProfileStatus status) {
        Profile profile = profileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));

        ProfileStatus previous = profile.getStatus();
        try {
            profile.changeStatus(status);
        } catch (InvalidStatusTransitionException exception) {
            log.warn("Refused status transition for profile ID: {}", id);
            throw exception;
        }

        profileRepository.save(profile);
        log.info("Profile ID: {} changed from {} to {}", id, previous, status);

        if (status == ProfileStatus.SUSPENDED) {
            eventPublisher.publishEvent(new ProfileSuspended(id));
        }
    }

    @Override
    public boolean isAdvertiserActive(Long advertiserId) {
        return profileRepository.findById(advertiserId)
                .filter(Advertiser.class::isInstance)
                .map(profile -> profile.getStatus() == ProfileStatus.ACTIVE)
                .orElse(false);
    }

    @Override
    public boolean isPublisherActive(Long publisherId) {
        return profileRepository.findById(publisherId)
                .filter(Publisher.class::isInstance)
                .map(profile -> profile.getStatus() == ProfileStatus.ACTIVE)
                .orElse(false);
    }

    @Override
    public boolean isPendingPublisher(Long profileId) {
        return profileRepository.findById(profileId)
                .filter(Publisher.class::isInstance)
                .map(profile -> profile.getStatus() == ProfileStatus.PENDING)
                .orElse(false);
    }

    @Override
    public boolean advertiserExists(Long advertiserId) {
        return profileRepository.findById(advertiserId)
                .filter(Advertiser.class::isInstance)
                .isPresent();
    }

    @Override
    public void requireActiveAdvertiser(Long advertiserId) {
        if (findAdvertiser(advertiserId).getStatus() != ProfileStatus.ACTIVE) {
            throw new BusinessRuleException("Advertiser is not active");
        }
    }

    @Override
    public List<String> findActivePublisherEmails() {
        return profileRepository.findPublisherEmailsByStatus(ProfileStatus.ACTIVE);
    }

    private Advertiser findAdvertiser(Long id) {
        return profileRepository.findById(id)
                .filter(Advertiser.class::isInstance)
                .map(Advertiser.class::cast)
                .orElseThrow(() -> new ResourceNotFoundException("Advertiser not found"));
    }

    private void ensureUniqueEmail(String email) {
        if (profileRepository.findByEmail(email).isPresent()) {
            throw new DuplicateEmailException();
        }
    }
    @Override
    public boolean isActive(Long profileId) {
        return profileRepository.findById(profileId)
                .map(profile -> profile.getStatus() == ProfileStatus.ACTIVE)
                .orElse(false);
    }
}
