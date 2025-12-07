package com.wisata.recommendation.service;

import com.wisata.recommendation.model.Destination;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Slf4j
@Service
public class RecommendationService {
    
    private static final double EARTH_RADIUS_KM = 6371.0;
    
    /**
     * Calculate Haversine distance between two coordinates
     */
    public double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        double lat1Rad = Math.toRadians(lat1);
        double lon1Rad = Math.toRadians(lon1);
        double lat2Rad = Math.toRadians(lat2);
        double lon2Rad = Math.toRadians(lon2);
        
        double dlat = lat2Rad - lat1Rad;
        double dlon = lon2Rad - lon1Rad;
        
        double a = Math.sin(dlat / 2) * Math.sin(dlat / 2) +
                   Math.cos(lat1Rad) * Math.cos(lat2Rad) *
                   Math.sin(dlon / 2) * Math.sin(dlon / 2);
        
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        
        double distance = EARTH_RADIUS_KM * c;
        return Math.round(distance * 100.0) / 100.0;
    }
    
    /**
     * Calculate distances for all destinations
     */
    public void calculateDistances(List<Destination> destinations, double userLat, double userLon) {
        for (Destination dest : destinations) {
            double distance = calculateDistance(userLat, userLon, dest.getLatitude(), dest.getLongitude());
            dest.setJarak(distance);
        }
    }
    
    /**
     * Rank destinations by weighted score (rating + distance)
     */
    public void rankDestinations(List<Destination> destinations, double weightRating, double weightDistance) {
        if (destinations.isEmpty()) {
            return;
        }
        
        // Normalize rating (0-5) to 0-100
        double maxRating = 5.0;
        
        // Get max distance for normalization
        double maxDistance = destinations.stream()
            .mapToDouble(Destination::getJarak)
            .max()
            .orElse(0.0);
        
        // Calculate scores
        for (Destination dest : destinations) {
            // Rating score (normalized to 0-100)
            double ratingScore = (dest.getRating() / maxRating) * 100;
            
            // Distance score (inverse normalized - closer is better)
            double distanceScore = maxDistance > 0 
                ? ((maxDistance - dest.getJarak()) / maxDistance) * 100
                : 100;
            
            // Weighted final score
            double score = (weightRating * ratingScore) + (weightDistance * distanceScore);
            dest.setScore(Math.round(score * 100.0) / 100.0);
        }
        
        // Sort by score descending
        destinations.sort(Comparator.comparingDouble(Destination::getScore).reversed());
    }
    
    /**
     * Sort destinations by distance (ascending) then by rating (descending)
     * Priority: Closest destinations first, then highest rated within similar distances
     */
    public void sortByRatingThenDistance(List<Destination> destinations) {
        destinations.sort(
            Comparator.comparingDouble(Destination::getJarak)
                .thenComparing(Comparator.comparingDouble(Destination::getRating).reversed())
        );
    }
    
    /**
     * Get top N recommendations
     */
    public List<Destination> getTopN(List<Destination> destinations, int n) {
        return destinations.stream()
            .limit(n)
            .toList();
    }
}
