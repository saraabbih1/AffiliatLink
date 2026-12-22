package ma.youcode.affiliatlink.offer.service;

import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.offer.CampaignView;
import ma.youcode.affiliatlink.offer.OfferApi;
import ma.youcode.affiliatlink.offer.dto.CreateOfferRequest;
import ma.youcode.affiliatlink.offer.dto.OfferResponse;
import ma.youcode.affiliatlink.offer.dto.UpdateOfferRequest;
import ma.youcode.affiliatlink.offer.entity.Offer;
import ma.youcode.affiliatlink.offer.entity.Tag;
import ma.youcode.affiliatlink.offer.mapper.CampaignMapper;
import ma.youcode.affiliatlink.offer.mapper.OfferMapper;
import ma.youcode.affiliatlink.offer.repository.CampaignRepository;
import ma.youcode.affiliatlink.offer.repository.OfferRepository;
import ma.youcode.affiliatlink.offer.repository.TagRepository;
import ma.youcode.affiliatlink.offer.specification.OfferSpecification;
import ma.youcode.affiliatlink.profile.ProfileApi;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class OfferService implements OfferApi {

    private static final Logger log =
            LoggerFactory.getLogger(OfferService.class);

    private final OfferRepository offerRepository;
    private final TagRepository tagRepository;
    private final OfferMapper offerMapper;
    private final ProfileApi profileApi;
    private final CampaignRepository campaignRepository;
    private final CampaignMapper campaignMapper;
    private final CurrentActor currentActor;

    public OfferService(
            OfferRepository offerRepository,
            TagRepository tagRepository,
            OfferMapper offerMapper,
            ProfileApi profileApi,
            CampaignRepository campaignRepository,
            CampaignMapper campaignMapper,
            CurrentActor currentActor) {

        this.offerRepository = offerRepository;
        this.tagRepository = tagRepository;
        this.offerMapper = offerMapper;
        this.profileApi = profileApi;
        this.campaignRepository = campaignRepository;
        this.campaignMapper = campaignMapper;
        this.currentActor = currentActor;
    }

    @Transactional
    public OfferResponse create(CreateOfferRequest request) {

        Long advertiserId = currentActor.requireAdvertiserProfileId();

        profileApi.requireActiveAdvertiser(advertiserId);

        CreateOfferRequest ownedRequest =
                new CreateOfferRequest(
                        advertiserId,
                        request.title(),
                        request.description(),
                        request.landingUrl(),
                        request.niche(),
                        request.tags());

        Offer offer = offerMapper.toEntity(ownedRequest);

        offer.setTags(resolveTags(request.tags()));

        Offer savedOffer = offerRepository.save(offer);

        log.atInfo()
                .addKeyValue("event", "offer.created")
                .log("Offer created");

        return offerMapper.toResponse(savedOffer);
    }

    @Transactional
    public OfferResponse update(Long id, UpdateOfferRequest request) {

        Offer offer = offerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Offer not found with id: " + id));

        currentActor.requireOwnership(offer.getAdvertiserId());

        offerMapper.updateEntity(request, offer);

        offer.setTags(resolveTags(request.tags()));

        Offer updatedOffer = offerRepository.save(offer);

        log.atInfo()
                .addKeyValue("event", "offer.updated")
                .log("Offer updated");

        return offerMapper.toResponse(updatedOffer);
    }

    @Transactional(readOnly = true)
    public OfferResponse getById(Long id) {

        Offer offer = offerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Offer not found with id: " + id));

        return offerMapper.toResponse(offer);
    }

    @Transactional(readOnly = true)
    public Page<OfferResponse> getAllOffers(
            Long advertiserId,
            String niche,
            String tag,
            String keyword,
            Pageable pageable) {

        Specification<Offer> spec =
                (root, query, cb) -> cb.conjunction();

        spec = spec
                .and(OfferSpecification.hasAdvertiserId(advertiserId))
                .and(OfferSpecification.hasNiche(niche))
                .and(OfferSpecification.hasTag(tag))
                .and(OfferSpecification.hasKeyword(keyword));

        return offerRepository.findAll(spec, pageable)
                .map(offerMapper::toResponse);
    }

    private Set<Tag> resolveTags(Set<String> names) {

        if (names == null || names.isEmpty()) {
            return new LinkedHashSet<>();
        }

        Set<String> normalizedNames = names.stream()
                .map(name -> name.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        return normalizedNames.stream()
                .map(name -> {
                    tagRepository.insertIfAbsent(name);
                    return tagRepository.findByName(name).orElseThrow();
                })
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsById(Long offerId) {
        return offerRepository.existsById(offerId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findAdvertiserIdByOfferId(Long offerId) {
        return offerRepository.findAdvertiserIdById(offerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findOfferIdsByAdvertiserId(Long advertiserId) {
        return offerRepository.findOfferIdsByAdvertiserId(advertiserId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CampaignView> getCampaign(Long campaignId) {
        return campaignRepository.findById(campaignId)
                .map(campaignMapper::toView);
    }
}