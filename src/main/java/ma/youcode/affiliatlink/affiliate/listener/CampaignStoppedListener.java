package ma.youcode.affiliatlink.affiliate.listener;

import ma.youcode.affiliatlink.affiliate.repository.ParticipationRepository;
import ma.youcode.affiliatlink.offer.CampaignStopped;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class CampaignStoppedListener {
    private final ParticipationRepository participations;

    public CampaignStoppedListener(ParticipationRepository participations) {
        this.participations = participations;
    }

    @ApplicationModuleListener
    public void on(CampaignStopped event) {
        participations.deactivateByCampaignId(event.campaignId());
    }
}
