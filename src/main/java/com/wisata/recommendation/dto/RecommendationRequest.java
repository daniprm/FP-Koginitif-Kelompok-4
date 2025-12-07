package com.wisata.recommendation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class RecommendationRequest {
    @NotBlank(message = "User URI is required")
    private String userUri;
    
    @NotEmpty(message = "At least one preference must be selected")
    private List<String> preferences;
    
    @NotNull(message = "Latitude is required")
    private Double latitude;
    
    @NotNull(message = "Longitude is required")
    private Double longitude;
    
    private Integer topN = 10;
}
