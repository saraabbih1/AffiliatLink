
package ma.youcode.affiliatlink.profile.controllers;

import jakarta.validation.Valid;
import ma.youcode.affiliatlink.profile.services.ProfileService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ma.youcode.affiliatlink.profile.dto.PublisherCreateRequest;
import ma.youcode.affiliatlink.profile.dto.PublisherResponse;
import ma.youcode.affiliatlink.common.ResourceNotFoundException;
import java.util.List;

@RestController
@RequestMapping("/api/publishers")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @PostMapping
    public ResponseEntity<PublisherResponse> createPublisher(
            @Valid @RequestBody PublisherCreateRequest request) {

        PublisherResponse created = profileService.createPublisher(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }


    @GetMapping("/{id}")
    public ResponseEntity<PublisherResponse> findPublisherById(
            @PathVariable Long id) {

        PublisherResponse publisher = profileService.findPublisherById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Publisher not found"));

        return ResponseEntity.ok(publisher);
    }

    @GetMapping
    public ResponseEntity<List<PublisherResponse>> findAllPublishers() {
        return ResponseEntity.ok(profileService.findAllPublishers());
    }
}
