package com.wisata.recommendation.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Destination {
    private String uri;
    private String nama;
    private double rating;
    private double latitude;
    private double longitude;
    private double jarak; // Calculated distance
    private double score; // Calculated score
}
