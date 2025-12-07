package com.wisata.recommendation.controller;

import com.wisata.recommendation.dto.ApiResponse;
import com.wisata.recommendation.model.Preference;
import com.wisata.recommendation.service.OntologyService;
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
public class PreferenceController {
    
    private final OntologyService ontologyService;
    
    @GetMapping("/preferences")
    public ResponseEntity<ApiResponse<List<Preference>>> getAllPreferences() {
        log.info("Fetching all preferences");
        
        try {
            List<Preference> preferences = ontologyService.getAllPreferences();
            return ResponseEntity.ok(ApiResponse.success(preferences));
            
        } catch (Exception e) {
            log.error("Error fetching preferences", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("Terjadi kesalahan: " + e.getMessage()));
        }
    }
}
