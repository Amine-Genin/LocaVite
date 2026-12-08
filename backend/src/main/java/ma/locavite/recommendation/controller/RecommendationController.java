package ma.locavite.recommendation.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.locavite.auth.domain.User;
import ma.locavite.recommendation.dto.VehicleSearchInteractionRequest;
import ma.locavite.recommendation.service.RecommendationService;
import ma.locavite.vehicle.dto.VehicleResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recommendations")
@Validated
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/vehicles")
    @PreAuthorize("hasRole('CLIENT')")
    public List<VehicleResponse> recommend(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String departureCity,
            @RequestParam(required = false) String arrivalCity) {
        return recommendationService.recommend(
                user.getId(), limit, city, departureCity, arrivalCity);
    }

    @GetMapping("/similar/{vehicleId}")
    public List<VehicleResponse> similar(
            @PathVariable Long vehicleId,
            @RequestParam(defaultValue = "3") @Min(1) @Max(20) int limit) {
        return recommendationService.similar(vehicleId, limit);
    }

    @PutMapping("/favorites/{vehicleId}")
    @PreAuthorize("hasRole('CLIENT')")
    public void setFavorite(
            @AuthenticationPrincipal User user,
            @PathVariable Long vehicleId,
            @RequestParam boolean favorite) {
        recommendationService.setFavorite(user.getId(), vehicleId, favorite);
    }

    @PostMapping("/searches")
    @PreAuthorize("hasRole('CLIENT')")
    public void recordSearch(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody VehicleSearchInteractionRequest search) {
        recommendationService.recordSearch(user.getId(), search);
    }
}
