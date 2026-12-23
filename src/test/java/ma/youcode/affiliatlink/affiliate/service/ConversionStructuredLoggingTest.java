package ma.youcode.affiliatlink.affiliate.service;

import static ma.youcode.affiliatlink.affiliate.TestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.entity.ConversionType;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.ConversionRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.CurrentActor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

class ConversionStructuredLoggingTest {

    private Logger logger;
    private Level previousLevel;
    private ListAppender<ILoggingEvent> appender;

    private CurrentActor user;
    private ConversionRegistrationService registration;
    private ConversionRepository repository;
    private ConversionMapper mapper;
    private ConversionService service;

    @BeforeEach
    void setUp() {

        logger = (Logger) LoggerFactory.getLogger(
                ConversionService.class);

        previousLevel = logger.getLevel();
        logger.setLevel(Level.INFO);

        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        user = mock(CurrentActor.class);
        registration = mock(ConversionRegistrationService.class);
        repository = mock(ConversionRepository.class);

        mapper = Mappers.getMapper(ConversionMapper.class);

        service = new ConversionService(
                user, registration, repository, mapper);

        when(user.requireAdvertiserProfileId()).thenReturn(15L);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        logger.setLevel(previousLevel);
        appender.stop();
    }

    @Test
    void observationsHaveControlledOutcomesAndNeverRetainPrivateErrors() {
        var registry = io.micrometer.observation.ObservationRegistry.create();
        var contexts = new java.util.ArrayList<io.micrometer.observation.Observation.Context>();
        registry.observationConfig().observationHandler(new io.micrometer.observation.ObservationHandler<io.micrometer.observation.Observation.Context>() {
            @Override public boolean supportsContext(io.micrometer.observation.Observation.Context context) { return true; }
            @Override public void onStop(io.micrometer.observation.Observation.Context context) { contexts.add(context); }
        });
        service.setObservationRegistry(registry);
        var conversion = conversion();
        var request = new PostbackRequest(conversion.getClick().getId(), "PRIVATE-ORDER", ConversionType.SALE, null);
        when(registration.register(15L, "PRIVATE-ORDER", request))
                .thenReturn(new ConversionResult(mapper.toResponse(conversion), true))
                .thenReturn(new ConversionResult(mapper.toResponse(conversion), false))
                .thenThrow(new IllegalStateException("private@example.test PRIVATE-ORDER"));
        service.register(request);
        service.register(request);
        assertThatThrownBy(() -> service.register(request)).isInstanceOf(IllegalStateException.class);
        assertThat(contexts).hasSize(3);
        assertThat(contexts).extracting(c -> c.getLowCardinalityKeyValue("resultat").getValue())
                .containsExactly("accepte", "doublon", "refuse");
        assertThat(contexts.get(2).getError().getMessage()).isEqualTo("Postback processing refused");
        assertThat(contexts.toString()).doesNotContain("private@example.test", "PRIVATE-ORDER", request.clickId().toString());
        assertThat(registry.getCurrentObservation()).isNull();
    }

    @Test
    void logsAcceptedPostback() {

        // Arrange
        var conversion = conversion();

        var request = new PostbackRequest(
                conversion.getClick().getId(),
                "CMD-PRIVATE-1001",
                ConversionType.SALE,
                null);

        when(registration.register(
                15L, "CMD-PRIVATE-1001", request))
                .thenReturn(new ConversionResult(
                        mapper.toResponse(conversion), true));

        // Act
        service.register(request);

        // Assert
        assertThat(appender.list).hasSize(1);

        var event = appender.list.get(0);

        assertThat(event.getLevel()).isEqualTo(Level.INFO);

        assertThat(event.getFormattedMessage())
                .isEqualTo("Postback processed");

        assertThat(event.getKeyValuePairs())
                .extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(
                        tuple("event", "affiliate.postback"),
                        tuple("result", "accepted"));

        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void logsDuplicatePostback() {

        // Arrange
        var conversion = conversion();

        var request = new PostbackRequest(
                conversion.getClick().getId(),
                "CMD-PRIVATE-1001",
                ConversionType.SALE,
                null);

        when(registration.register(
                15L, "CMD-PRIVATE-1001", request))
                .thenThrow(new DataIntegrityViolationException(
                        "Private database information"));

        when(repository.findByAdvertiserIdAndOrderId(
                15L, "CMD-PRIVATE-1001"))
                .thenReturn(Optional.of(conversion));

        // Act
        service.register(request);

        // Assert
        assertThat(appender.list).hasSize(1);

        var event = appender.list.get(0);

        assertThat(event.getLevel()).isEqualTo(Level.INFO);

        assertThat(event.getFormattedMessage())
                .isEqualTo("Postback processed");

        assertThat(event.getKeyValuePairs())
                .extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(
                        tuple("event", "affiliate.postback"),
                        tuple("result", "duplicate"));

        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void logsRefusedPostbackWithControlledReason() {

        // Arrange
        var request = new PostbackRequest(
                click(true).getId(),
                "CMD-PRIVATE-1001",
                ConversionType.SALE,
                null);

        when(registration.register(
                15L, "CMD-PRIVATE-1001", request))
                .thenThrow(new BusinessRuleException(
                        "The click attribution window has expired"));

        when(repository.findByAdvertiserIdAndOrderId(
                15L, "CMD-PRIVATE-1001"))
                .thenReturn(Optional.empty());

        // Act
        assertThatThrownBy(() -> service.register(request))
                .isInstanceOf(BusinessRuleException.class);

        // Assert
        assertThat(appender.list).hasSize(1);

        var event = appender.list.get(0);

        assertThat(event.getLevel()).isEqualTo(Level.WARN);

        assertThat(event.getFormattedMessage())
                .isEqualTo("Postback refused");

        assertThat(event.getKeyValuePairs())
                .extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(
                        tuple("event", "affiliate.postback"),
                        tuple("result", "refused"),
                        tuple("reason", "attribution_expired"));

        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void neverLogsSensitiveExceptionInformation() {

        // Arrange
        var request = new PostbackRequest(
                click(true).getId(),
                "CMD-PRIVATE-1001",
                ConversionType.SALE,
                null);

        String sensitiveMessage =
                "email=test@example.com password=fake-password "
                        + "token=fake-token ip=192.0.2.1";

        when(registration.register(
                15L, "CMD-PRIVATE-1001", request))
                .thenThrow(new IllegalStateException(sensitiveMessage));

        // Act
        assertThatThrownBy(() -> service.register(request))
                .isInstanceOf(IllegalStateException.class);

        // Assert
        assertThat(appender.list).hasSize(1);

        var event = appender.list.get(0);

        assertThat(event.getFormattedMessage())
                .isEqualTo("Postback refused");

        assertThat(event.getKeyValuePairs())
                .extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(
                        tuple("event", "affiliate.postback"),
                        tuple("result", "refused"),
                        tuple("reason", "unexpected_error"));

        String loggedContent =
                event.getFormattedMessage()
                        + event.getKeyValuePairs();

        assertThat(loggedContent)
                .doesNotContain(
                        "test@example.com",
                        "fake-password",
                        "fake-token",
                        "192.0.2.1",
                        "CMD-PRIVATE-1001",
                        request.clickId().toString());

        assertThat(event.getThrowableProxy()).isNull();
    }
}
