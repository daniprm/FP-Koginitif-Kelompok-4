package com.wisata.recommendation.controller;

import com.wisata.recommendation.dto.ApiResponse;
import com.wisata.recommendation.dto.LocationRequest;
import com.wisata.recommendation.dto.LocationResponse;
import com.wisata.recommendation.service.OntologyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {
    
    private final OntologyService ontologyService;
    
    @GetMapping("/location")
    public ResponseEntity<ApiResponse<LocationResponse>> getLocation(@RequestParam String userUri) {
        log.info("Getting location for user: {}", userUri);
        
        try {
            LocationResponse location = ontologyService.getUserLocation(userUri);
            return ResponseEntity.ok(ApiResponse.success(location));
        } catch (Exception e) {
            log.error("Error getting user location", e);
            return ResponseEntity.status(500)
                .body(ApiResponse.error("Gagal mengambil lokasi: " + e.getMessage()));
        }
    }
    
    @PutMapping("/location")
    public ResponseEntity<ApiResponse<String>> updateLocation(@Valid @RequestBody LocationRequest request) {
        log.info("Updating location for user: {} to ({}, {})", 
            request.getUserUri(), request.getLatitude(), request.getLongitude());
        
        try {
            ontologyService.updateUserLocation(
                request.getUserUri(),
                request.getLatitude(),
                request.getLongitude()
            );
            
            log.info("Location updated successfully for user: {}", request.getUserUri());
            return ResponseEntity.ok(ApiResponse.success("Lokasi berhasil diperbarui"));
        } catch (Exception e) {
            log.error("Error updating user location", e);
            return ResponseEntity.status(500)
                .body(ApiResponse.error("Gagal memperbarui lokasi: " + e.getMessage()));
        }
    }
}
