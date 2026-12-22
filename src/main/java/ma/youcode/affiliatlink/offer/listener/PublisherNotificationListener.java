package ma.youcode.affiliatlink.offer.listener;

import ma.youcode.affiliatlink.offer.AdvertiserCampaignsPaused;
import ma.youcode.affiliatlink.profile.ProfileApi;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class PublisherNotificationListener {

    private static final Logger log =
            LoggerFactory.getLogger(PublisherNotificationListener.class);

    private final ProfileApi profileApi;
    private final JavaMailSender mailSender;
    private final String from;

    public PublisherNotificationListener(
            ProfileApi profileApi,
            JavaMailSender mailSender,
            @Value("${affiliatlink.notifications.from}") String from) {

        this.profileApi = profileApi;
        this.mailSender = mailSender;
        this.from = from;
    }

    @ApplicationModuleListener
    public void onCampaignsPaused(AdvertiserCampaignsPaused event) {

        int sent = 0;

        for (String email : profileApi.findActivePublisherEmails()) {

            SimpleMailMessage message = new SimpleMailMessage();

            message.setFrom(from);
            message.setTo(email);
            message.setSubject("AffiliateLink : campagnes mises en pause");

            message.setText(
                    "Les campagnes " + event.campaignIds()
                            + " de l'annonceur " + event.advertiserId()
                            + " ont été mises en pause. "
                            + "Veuillez arrêter de partager les liens "
                            + "de ces campagnes sur vos réseaux sociaux.");

            try {
                mailSender.send(message);

            } catch (MailException exception) {

                log.atError()
                        .addKeyValue("event", "publisher.notification")
                        .addKeyValue("result", "failed")
                        .addKeyValue("reason", "delivery_failed")
                        .log("Publisher notification delivery failed");

                throw new IllegalStateException(
                        "Publisher notification delivery failed; retry is required");
            }

            sent++;
        }

        log.atInfo()
                .addKeyValue("event", "publisher.notification")
                .addKeyValue("result", "success")
                .addKeyValue("count", sent)
                .log("Campaign pause notifications sent");
    }
}