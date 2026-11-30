
package ma.youcode.affiliatlink.offer.controller;

import jakarta.validation.Valid;
import ma.youcode.affiliatlink.common.InvalidRequestException;
import ma.youcode.affiliatlink.offer.dto.CreateOfferRequest;
import ma.youcode.affiliatlink.offer.dto.OfferResponse;
import ma.youcode.affiliatlink.offer.dto.UpdateOfferRequest;
import ma.youcode.affiliatlink.offer.service.OfferService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
@RestController
@RequestMapping("/api/offres")
public class OfferController {

    private final OfferService offerService;

    public OfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @PostMapping
    public ResponseEntity<OfferResponse> create(
            @Valid @RequestBody CreateOfferRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(offerService.create(request));
    }

    @PutMapping("/{id}")
    public OfferResponse update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOfferRequest request
    ) {
        return offerService.update(id, request);
    }

    @GetMapping("/{id}")
    public OfferResponse getById(@PathVariable Long id) {
        return offerService.getById(id);
    }

    @GetMapping
    public Page<OfferResponse> getAllOffers(
            @RequestParam(required = false) Long advertiserId,
            @RequestParam(required = false) String niche,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort
    ) {
        if (page < 0) throw new InvalidRequestException("page", "Page must be zero or greater");
        if (size < 1 || size > 200) throw new InvalidRequestException("size", "Size must be between 1 and 200");
        String[] parts = sort.split(",", -1);
        if (parts.length > 2 || !java.util.Set.of("id", "title", "niche", "advertiserId", "createdAt")
                .contains(parts[0])) {
            throw new InvalidRequestException("sort", "Allowed sort fields: id, title, niche, advertiserId, createdAt");
        }
        String direction = parts.length == 2 ? parts[1] : "asc";
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new InvalidRequestException("sort", "Sort direction must be asc or desc");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.fromString(direction), parts[0]));

        return offerService.getAllOffers(
                advertiserId, niche, tag, keyword, pageable
        );
    }
}
