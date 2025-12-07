package com.wisata.recommendation.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {
    private String uri;
    private String nama;
    private String email;
    private double latitude;
    private double longitude;
}
