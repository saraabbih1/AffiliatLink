package ma.youcode.affiliatlink.affiliate.controller;

import ma.youcode.affiliatlink.affiliate.dto.AdvertiserPerformanceResponse;
import ma.youcode.affiliatlink.affiliate.dto.CommissionResponse;
import ma.youcode.affiliatlink.affiliate.dto.PublisherPerformanceResponse;
import ma.youcode.affiliatlink.affiliate.entity.CommissionStatus;
import ma.youcode.affiliatlink.affiliate.service.PerformanceService;

import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PerformanceController {

    private final PerformanceService service;

    public PerformanceController(PerformanceService service) {
        this.service = service;
    }

    @GetMapping("/publishers/me/performances")
    public Page<PublisherPerformanceResponse> publisher(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.publisher(page, size);
    }

    @GetMapping("/advertisers/me/performances")
    public Page<AdvertiserPerformanceResponse> advertiser(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.advertiser(page, size);
    }

    @GetMapping("/advertisers/me/campaigns/{campaignId}/performances")
    public AdvertiserPerformanceResponse campaign(@PathVariable Long campaignId) {
        return service.campaign(campaignId);
    }

    @GetMapping("/publishers/me/commissions")
    public Page<CommissionResponse> publisherCommissions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) CommissionStatus status) {
        return service.publisherCommissions(page, size, status);
    }

    @GetMapping("/advertisers/me/campaigns/{campaignId}/commissions")
    public Page<CommissionResponse> campaignCommissions(
            @PathVariable Long campaignId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) CommissionStatus status) {
        return service.campaignCommissions(campaignId, page, size, status);
    }
}
