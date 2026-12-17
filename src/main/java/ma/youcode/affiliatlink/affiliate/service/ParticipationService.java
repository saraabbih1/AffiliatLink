package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.dto.ParticipationResponse;
import ma.youcode.affiliatlink.affiliate.entity.Participation;
import ma.youcode.affiliatlink.affiliate.mapper.ParticipationMapper;
import ma.youcode.affiliatlink.affiliate.repository.ParticipationRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.profile.ProfileApi;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@Transactional
public class ParticipationService {

    private final CurrentActor currentUser;
    private final ProfileApi profileApi;
    private final CampaignApi campaignApi;
    private final ParticipationRepository participationRepository;
    private final ParticipationMapper participationMapper;
    private final String publicBaseUrl;

    public ParticipationService(
            CurrentActor currentUser,
            ProfileApi profileApi,
            CampaignApi campaignApi,
            ParticipationRepository participationRepository,
            ParticipationMapper participationMapper,
            @Value("${affiliatlink.affiliate.public-base-url:http://localhost:8081}")
                    String publicBaseUrl) {
        this.currentUser = currentUser;
        this.profileApi = profileApi;
        this.campaignApi = campaignApi;
        this.participationRepository = participationRepository;
        this.participationMapper = participationMapper;
        this.publicBaseUrl = publicBaseUrl;
    }

    public ParticipationResponse joinCampaign(Long campaignId) {
        Long publisherId = currentUser.requirePublisherProfileId();

        if (!profileApi.isPublisherActive(publisherId)) {
            throw new BusinessRuleException("Only an ACTIVE publisher can join a campaign");
        }

        // The campaign stays locked until the participation is committed.
        campaignApi.getActivePayoutTermsForUpdate(campaignId);

        if (participationRepository.existsByPublisherIdAndCampaignId(publisherId, campaignId)) {
            throw new BusinessRuleException("The publisher already participates in this campaign");
        }

        Participation participation = new Participation(publisherId, campaignId);

        Participation saved = participationRepository.saveAndFlush(participation);

        String affiliateLink =
                UriComponentsBuilder.fromUriString(publicBaseUrl)
                        .pathSegment("r", saved.getCode())
                        .build()
                        .toUriString();

        return participationMapper.toResponse(saved, affiliateLink);
    }
}
