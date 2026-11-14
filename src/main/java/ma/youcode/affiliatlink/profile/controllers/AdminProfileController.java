package ma.youcode.affiliatlink.profile.controllers;

import jakarta.validation.Valid;
import ma.youcode.affiliatlink.profile.services.ProfileService;
import ma.youcode.affiliatlink.profile.dto.UpdateProfileStatusRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/profiles")
public class AdminProfileController {

    private final ProfileService profileService;

    public AdminProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Void> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProfileStatusRequest request) {

        profileService.updateProfileStatus(id, request.status());

        return ResponseEntity.noContent().build();
    }
}