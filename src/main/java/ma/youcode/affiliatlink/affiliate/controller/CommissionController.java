package ma.youcode.affiliatlink.affiliate.controller;

import jakarta.validation.Valid;

import ma.youcode.affiliatlink.affiliate.dto.CommissionResponse;
import ma.youcode.affiliatlink.affiliate.dto.RejectCommissionRequest;
import ma.youcode.affiliatlink.affiliate.service.CommissionDecisionService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/commissions")
public class CommissionController {

    private final CommissionDecisionService decisionService;

    public CommissionController(CommissionDecisionService decisionService) {
        this.decisionService = decisionService;
    }

    @PatchMapping("/{commissionId}/validate")
    public ResponseEntity<CommissionResponse> approve(
            @PathVariable("commissionId") Long commissionId) {
        return ResponseEntity.ok(decisionService.approve(commissionId));
    }

    @PatchMapping("/{commissionId}")
    public ResponseEntity<CommissionResponse> decide(
            @PathVariable Long commissionId,
            @Valid @RequestBody
                    ma.youcode.affiliatlink.affiliate.dto.CommissionDecisionRequest request) {
        if (request.decision()
                == ma.youcode.affiliatlink.affiliate.dto.CommissionDecisionRequest.Decision
                        .VALIDER) {
            return ResponseEntity.ok(decisionService.approve(commissionId));
        }
        if (request.motif() == null || request.motif().isBlank()) {
            throw new ma.youcode.affiliatlink.common.InvalidRequestException(
                    "motif", "A rejection reason is required");
        }
        return ResponseEntity.ok(
                decisionService.reject(commissionId, new RejectCommissionRequest(request.motif())));
    }

    @PatchMapping("/{commissionId}/reject")
    public ResponseEntity<CommissionResponse> reject(
            @PathVariable("commissionId") Long commissionId,
            @Valid @RequestBody RejectCommissionRequest request) {
        return ResponseEntity.ok(decisionService.reject(commissionId, request));
    }
}
