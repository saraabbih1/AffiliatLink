package ma.youcode.affiliatlink.affiliate.service;

import ma.youcode.affiliatlink.affiliate.dto.PostbackRequest;
import ma.youcode.affiliatlink.affiliate.mapper.ConversionMapper;
import ma.youcode.affiliatlink.affiliate.repository.ConversionRepository;
import ma.youcode.affiliatlink.common.BusinessRuleException;
import ma.youcode.affiliatlink.common.CurrentActor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class ConversionService {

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
        Long advertiserId = currentUserApi.requireAdvertiserProfileId();

        String orderId = request.orderId().strip();

        try {
            return registrationService.register(advertiserId, orderId, request);
        } catch (DataIntegrityViolationException | BusinessRuleException exception) {
            return conversionRepository
                    .findByAdvertiserIdAndOrderId(advertiserId, orderId)
                    .map(
                            existing ->
                                    new ConversionResult(
                                            conversionMapper.toResponse(existing), false))
                    .orElseThrow(() -> exception);
        }
    }
}
