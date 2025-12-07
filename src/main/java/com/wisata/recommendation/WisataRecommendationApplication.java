package com.wisata.recommendation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class WisataRecommendationApplication {

    public static void main(String[] args) {
        SpringApplication.run(WisataRecommendationApplication.class, args);
        System.out.println("=".repeat(60));
        System.out.println("🚀 Sistem Rekomendasi Wisata Surabaya - API Server");
        System.out.println("=".repeat(60));
        System.out.println("Server running on: http://localhost:8080");
        System.out.println("\nAvailable endpoints:");
        System.out.println("  POST /api/login             - Login user");
        System.out.println("  GET  /api/preferences       - Get all preference categories");
        System.out.println("  POST /api/recommend         - Get recommendations");
        System.out.println("=".repeat(60));
        System.out.println("\n✨ Server ready to accept requests!\n");
    }
}
