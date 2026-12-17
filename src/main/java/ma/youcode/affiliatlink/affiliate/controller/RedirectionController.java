package ma.youcode.affiliatlink.affiliate.controller;

import jakarta.servlet.http.HttpServletRequest;

import ma.youcode.affiliatlink.affiliate.service.TrackingService;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class RedirectionController {

    private final TrackingService trackingService;

    public RedirectionController(TrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @GetMapping("/r/{code}")
    public ResponseEntity<Void> redirect(
            @PathVariable("code") String code, HttpServletRequest request) {
        URI destination = trackingService.track(code, request.getRemoteAddr());

        return ResponseEntity.status(HttpStatus.FOUND)
                .cacheControl(CacheControl.noStore())
                .location(destination)
                .build();
    }
}
