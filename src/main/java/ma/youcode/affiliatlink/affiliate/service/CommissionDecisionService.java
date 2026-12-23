package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.dto.CommissionResponse;
import ma.youcode.affiliatlink.affiliate.dto.RejectCommissionRequest;
import ma.youcode.affiliatlink.affiliate.entity.Commission;
import ma.youcode.affiliatlink.affiliate.mapper.CommissionMapper;
import ma.youcode.affiliatlink.affiliate.repository.CommissionRepository;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.offer.CampaignApi;
import ma.youcode.affiliatlink.offer.CampaignConversionPolicy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CommissionDecisionService {

    private ma.youcode.affiliatlink.common.BusinessMetrics metrics;

    @org.springframework.beans.factory.annotation.Autowired
    public void setMetrics(ma.youcode.affiliatlink.common.BusinessMetrics metrics) {
        this.metrics = metrics;
    }

    private static final Logger log =
            LoggerFactory.getLogger(CommissionDecisionService.class);

    private final CommissionRepository commissionRepository;
    private final CurrentActor currentUserApi;
    private final CampaignApi campaignApi;
    private final CommissionMapper commissionMapper;
    private final Clock clock;

    public CommissionDecisionService(
            CommissionRepository commissionRepository,
            CurrentActor currentUserApi,
            CampaignApi campaignApi,
            CommissionMapper commissionMapper,
            Clock clock) {

        this.commissionRepository = commissionRepository;
        this.currentUserApi = currentUserApi;
        this.campaignApi = campaignApi;
        this.commissionMapper = commissionMapper;
        this.clock = clock;
    }

    public CommissionResponse approve(Long commissionId) {
        Long advertiserId = currentUserApi.requireAdvertiserProfileId();

        Commission commission =
                findOwnedCommissionForDecision(commissionId, advertiserId);

        commission.approve(clock.instant());
        if (metrics != null) metrics.decision(true);

        commissionRepository.flush();

        log.atInfo()
                .addKeyValue("event", "affiliate.commission.decision")
                .addKeyValue("decision", "approved")
                .log("Commission approved");

        return commissionMapper.toResponse(commission);
    }

    public CommissionResponse reject(
            Long commissionId, RejectCommissionRequest request) {

        Long advertiserId = currentUserApi.requireAdvertiserProfileId();

        Commission commission =
                findOwnedCommissionForDecision(commissionId, advertiserId);

        commission.reject(request.reason(), clock.instant());
        if (metrics != null) metrics.decision(false);

        commissionRepository.flush();

        log.atInfo()
                .addKeyValue("event", "affiliate.commission.decision")
                .addKeyValue("decision", "rejected")
                .log("Commission rejected");

        return commissionMapper.toResponse(commission);
    }

    private Commission findOwnedCommissionForDecision(
            Long commissionId, Long advertiserId) {

        Long campaignId =
                commissionRepository
                        .findCampaignIdByCommissionId(commissionId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Commission not found with id: " + commissionId));

        CampaignConversionPolicy policy =
                campaignApi.getConversionPolicy(campaignId);

        if (!Objects.equals(policy.advertiserId(), advertiserId)) {
            throw new ForbiddenOperationException();
        }

        campaignApi.getPayoutTermsForUpdate(campaignId);

        return commissionRepository
                .findByIdForDecision(commissionId)
                .orElseThrow(
                        () -> new ResourceNotFoundException(
                                "Commission not found with id: " + commissionId));
    }
}
