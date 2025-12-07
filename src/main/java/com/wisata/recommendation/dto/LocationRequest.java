package com.wisata.recommendation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class LocationRequest {
    
    @NotBlank(message = "User URI tidak boleh kosong")
    private String userUri;
    
    @NotNull(message = "Latitude tidak boleh kosong")
    @Min(value = -90, message = "Latitude harus antara -90 dan 90")
    @Max(value = 90, message = "Latitude harus antara -90 dan 90")
    private Double latitude;
    
    @NotNull(message = "Longitude tidak boleh kosong")
    @Min(value = -180, message = "Longitude harus antara -180 dan 180")
    @Max(value = 180, message = "Longitude harus antara -180 dan 180")
    private Double longitude;
}
