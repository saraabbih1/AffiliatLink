package ma.youcode.affiliatlink.offer.listener;

import ma.youcode.affiliatlink.common.BudgetEpuise;
import ma.youcode.affiliatlink.offer.service.CampaignService;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class BudgetExhaustedListener {
    private final CampaignService campaigns;

    public BudgetExhaustedListener(CampaignService campaigns) {
        this.campaigns = campaigns;
    }

    @ApplicationModuleListener
    public void on(BudgetEpuise event) {
        campaigns.pauseForExhaustedBudget(event.campaignId());
    }
}
