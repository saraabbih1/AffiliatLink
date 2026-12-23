package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.ConversionRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.CurrentActor;
import ma.youcode.affiliatlink.common.ForbiddenOperationException;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import ma.youcode.affiliatlink.common.InvalidRequestException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class ConversionService {

    private io.micrometer.observation.ObservationRegistry observations = io.micrometer.observation.ObservationRegistry.NOOP;

    @org.springframework.beans.factory.annotation.Autowired
    public void setObservationRegistry(io.micrometer.observation.ObservationRegistry observations) {
        this.observations = observations;
    }

    private static final Logger log =
            LoggerFactory.getLogger(ConversionService.class);

    private final CurrentActor currentUserApi;
    private final ConversionRegistrationService registrationService;
    private final ConversionRepository conversionRepository;
    private final ConversionMapper conversionMapper;

    public ConversionService(
            CurrentActor currentUserApi,
            ConversionRegistrationService registrationService,
            ConversionRepository conversionRepository,
            ConversionMapper conversionMapper) {

        this.currentUserApi = currentUserApi;
        this.registrationService = registrationService;
        this.conversionRepository = conversionRepository;
        this.conversionMapper = conversionMapper;
    }

    public ConversionResult register(PostbackRequest request) {

        var observation = io.micrometer.observation.Observation.start("affiliate.postback.process", observations);
        try (var scope = observation.openScope()) {
            try {
                var result = process(request);
                observation.lowCardinalityKeyValue("resultat", result.created() ? "accepte" : "doublon");
                observation.lowCardinalityKeyValue("raison", "AUCUNE");
                return result;
            } catch (RuntimeException exception) {
                observation.lowCardinalityKeyValue("resultat", "refuse");
                observation.lowCardinalityKeyValue("raison", metricReason(exception));
                observation.error(new IllegalStateException("Postback processing refused"));
                throw exception;
            }
        } finally { observation.stop(); }
    }

    private ConversionResult process(PostbackRequest request) {

        try {
            ConversionResult result = registerConversion(request);

            log.atInfo()
                    .addKeyValue("event", "affiliate.postback")
                    .addKeyValue(
                            "result",
                            result.created() ? "accepted" : "duplicate")
                    .log("Postback processed");

            return result;

        } catch (RuntimeException exception) {

            var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet) {
                servlet.getRequest().setAttribute("affiliate.postback.reason", metricReason(exception));
            }

            log.atWarn()
                    .addKeyValue("event", "affiliate.postback")
                    .addKeyValue("result", "refused")
                    .addKeyValue("reason", resolveReason(exception))
                    .log("Postback refused");

            throw exception;
        }
    }

    private ConversionResult registerConversion(PostbackRequest request) {

        Long advertiserId =
                currentUserApi.requireAdvertiserProfileId();

        String orderId = request.orderId().strip();

        try {
            return registrationService.register(
                    advertiserId, orderId, request);

        } catch (DataIntegrityViolationException |
                 BusinessRuleException exception) {

            return conversionRepository
                    .findByAdvertiserIdAndOrderId(advertiserId, orderId)
                    .map(existing ->
                            new ConversionResult(
                                    conversionMapper.toResponse(existing),
                                    false))
                    .orElseThrow(() -> exception);
        }
    }

    private String metricReason(RuntimeException exception) {
        return switch (resolveReason(exception)) {
            case "resource_not_found" -> "CLIC_INCONNU";
            case "forbidden" -> "AUTRE_MARQUE";
            case "attribution_expired" -> "FENETRE_DEPASSEE";
            case "incompatible_conversion_type" -> "TYPE_INCOMPATIBLE";
            case "insufficient_budget" -> "BUDGET_EPUISE";
            default -> "AUCUNE";
        };
    }

    private String resolveReason(RuntimeException exception) {

        if (exception instanceof ForbiddenOperationException) {
            return "forbidden";
        }

        if (exception instanceof ResourceNotFoundException) {
            return "resource_not_found";
        }

        if (exception instanceof InvalidRequestException) {
            return "invalid_request";
        }

        if (exception instanceof DataIntegrityViolationException) {
            return "data_conflict";
        }

        if (exception instanceof BusinessRuleException) {

            String message = exception.getMessage();

            if ("The click attribution window has expired".equals(message)) {
                return "attribution_expired";
            }

            if ("Campaign budget is insufficient".equals(message)) {
                return "insufficient_budget";
            }

            if ("Conversion type is not compatible with the campaign"
                    .equals(message)) {
                return "incompatible_conversion_type";
            }

            return "business_rule";
        }

        return "unexpected_error";
    }
}
