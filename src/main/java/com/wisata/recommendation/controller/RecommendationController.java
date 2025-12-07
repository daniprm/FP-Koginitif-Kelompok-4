package com.wisata.recommendation.controller;

import com.wisata.recommendation.dto.ApiResponse;
import com.wisata.recommendation.dto.RecommendationRequest;
import com.wisata.recommendation.model.Destination;
import com.wisata.recommendation.service.OntologyService;
import com.wisata.recommendation.service.RecommendationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RecommendationController {
    
    private final OntologyService ontologyService;
    private final RecommendationService recommendationService;
    
    @PostMapping("/recommend")
    public ResponseEntity<ApiResponse<List<Destination>>> getRecommendations(
            @Valid @RequestBody RecommendationRequest request) {
        
        log.info("Getting recommendations for user: {}", request.getUserUri());
        
        try {
            // Step 1: Update user preferences and apply SWRL rule
            ontologyService.updateUserPreferences(request.getUserUri(), request.getPreferences());
            
            // Step 2: Get recommended destinations
            List<Destination> destinations = ontologyService.getRecommendedDestinations(request.getUserUri());
            
            if (destinations.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error("Tidak ada destinasi yang sesuai dengan preferensi Anda"));
            }
            
            // Step 3: Calculate distances
            recommendationService.calculateDistances(
                destinations, 
                request.getLatitude(), 
                request.getLongitude()
            );
            
            // Step 4: Sort by rating (desc) then distance (asc)
            recommendationService.sortByRatingThenDistance(destinations);
            
            // Step 5: Get top N
            List<Destination> topDestinations = recommendationService.getTopN(
                destinations, 
                request.getTopN()
            );
            
            log.info("Returning {} recommendations", topDestinations.size());
            return ResponseEntity.ok(ApiResponse.success(topDestinations));
            
        } catch (Exception e) {
            log.error("Error getting recommendations", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("Terjadi kesalahan: " + e.getMessage()));
        }
    }
}
