package com.wisata.recommendation.controller;

import com.wisata.recommendation.dto.ApiResponse;
import com.wisata.recommendation.dto.LoginRequest;
import com.wisata.recommendation.dto.SignupRequest;
import com.wisata.recommendation.model.User;
import com.wisata.recommendation.service.OntologyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {
    
    private final OntologyService ontologyService;
    
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<User>> login(@Valid @RequestBody LoginRequest request) {
        log.info("Login attempt for email: {}", request.getEmail());
        
        try {
            Optional<User> user = ontologyService.authenticateUser(
                request.getEmail(), 
                request.getPassword()
            );
            
            if (user.isPresent()) {
                log.info("Login successful for: {}", request.getEmail());
                return ResponseEntity.ok(ApiResponse.success(user.get()));
            } else {
                log.warn("Login failed for: {}", request.getEmail());
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Email atau password salah"));
            }
            
        } catch (Exception e) {
            log.error("Error during login", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("Terjadi kesalahan: " + e.getMessage()));
        }
    }
    
    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<User>> signup(@Valid @RequestBody SignupRequest request) {
        log.info("Signup attempt for email: {}", request.getEmail());
        
        try {
            // Check if user already exists
            Optional<User> existingUser = ontologyService.findUserByEmail(request.getEmail());
            if (existingUser.isPresent()) {
                log.warn("Signup failed - email already exists: {}", request.getEmail());
                return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error("Email sudah terdaftar"));
            }
            
            // Create new user
            User newUser = ontologyService.createUser(
                request.getNama(),
                request.getEmail(),
                request.getPassword()
            );
            
            log.info("Signup successful for: {}", request.getEmail());
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(newUser));
            
        } catch (Exception e) {
            log.error("Error during signup", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("Terjadi kesalahan: " + e.getMessage()));
        }
    }
}
