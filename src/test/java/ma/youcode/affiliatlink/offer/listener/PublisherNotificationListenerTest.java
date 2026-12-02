package ma.youcode.affiliatlink.offer.listener;

import ma.youcode.affiliatlink.offer.AdvertiserCampaignsPaused;
import ma.youcode.affiliatlink.profile.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublisherNotificationListenerTest {
    @Mock private ProfileApi profiles;
    @Mock private JavaMailSender mail;
    private PublisherNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new PublisherNotificationListener(profiles, mail, "test@affiliatlink.local");
    }

    @Test
    void shouldNotifyEachActivePublisherIndividually() {
        // Given
        when(profiles.findActivePublisherEmails()).thenReturn(List.of("first@test.com", "second@test.com"));
        // When
        listener.onCampaignsPaused(new AdvertiserCampaignsPaused(7L, List.of(10L, 11L)));
        // Then
        ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, times(2)).send(messages.capture());
        assertThat(messages.getAllValues()).extracting(message -> message.getTo()[0])
                .containsExactly("first@test.com", "second@test.com");
        assertThat(messages.getAllValues()).allSatisfy(message -> {
            assertThat(message.getTo()).hasSize(1);
            assertThat(message.getFrom()).isEqualTo("test@affiliatlink.local");
            assertThat(message.getSubject()).isEqualTo("AffiliateLink : campagnes mises en pause");
            assertThat(message.getText()).contains("10", "11", "7");
        });
    }

    @Test
    void shouldNotSendWhenNoPublisherIsActive() {
        when(profiles.findActivePublisherEmails()).thenReturn(List.of());
        listener.onCampaignsPaused(new AdvertiserCampaignsPaused(7L, List.of(10L)));
        verifyNoInteractions(mail);
    }

    @Test
    void shouldExposeDeliveryFailureToTheModulithRetryMechanism() {
        when(profiles.findActivePublisherEmails()).thenReturn(List.of("first@test.com"));
        doThrow(new MailSendException("SMTP unavailable")).when(mail).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> listener.onCampaignsPaused(new AdvertiserCampaignsPaused(7L, List.of(10L))))
                .isInstanceOf(IllegalStateException.class).hasMessage("Publisher notification delivery failed; retry is required");
    }
}
