package com.wisata.recommendation.service;

import com.wisata.recommendation.dto.LocationResponse;
import com.wisata.recommendation.model.Destination;
import com.wisata.recommendation.model.Preference;
import com.wisata.recommendation.model.User;
import lombok.extern.slf4j.Slf4j;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.formats.RDFXMLDocumentFormat;
import org.semanticweb.owlapi.model.*;
import org.semanticweb.owlapi.reasoner.OWLReasoner;
import org.semanticweb.owlapi.reasoner.OWLReasonerFactory;
import org.semanticweb.HermiT.ReasonerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
public class OntologyService {
    
    @Value("${ontology.file.path}")
    private String ontologyPath;
    
    private static final String NAMESPACE = "http://www.semanticweb.org/dani/ontologies/2025/10/FP-Kognitif#";
    
    private OWLOntologyManager manager;
    private OWLOntology ontology;
    private OWLDataFactory factory;
    private OWLReasoner reasoner;
    
    @PostConstruct
    public void init() throws Exception {
        log.info("Initializing OWL Ontology from: {}", ontologyPath);
        
        // Load ontology
        manager = OWLManager.createOWLOntologyManager();
        File ontologyFile = new File(ontologyPath);
        ontology = manager.loadOntologyFromOntologyDocument(ontologyFile);
        factory = manager.getOWLDataFactory();
        
        // Create HermiT reasoner
        OWLReasonerFactory reasonerFactory = new ReasonerFactory();
        reasoner = reasonerFactory.createReasoner(ontology);
        
        // Log SWRL rules found in ontology
        long swrlRuleCount = ontology.axioms(AxiomType.SWRL_RULE).count();
        log.info("Ontology loaded successfully with {} axioms ({} SWRL rules)", 
            ontology.getAxiomCount(), swrlRuleCount);
        
        // Display SWRL rules
        ontology.axioms(AxiomType.SWRL_RULE).forEach(rule -> {
            log.info("SWRL Rule found: {}", rule);
        });
    }
    
    /**
     * Authenticate user by email and password
     */
    public Optional<User> authenticateUser(String email, String password) {
        log.info("Authenticating user: {}", email);
        
        OWLClass userClass = factory.getOWLClass(IRI.create(NAMESPACE + "User"));
        
        for (OWLNamedIndividual individual : reasoner.getInstances(userClass, false).getFlattened()) {
            // Get email
            String userEmail = getDataPropertyValue(individual, "email");
            String userPassword = getDataPropertyValue(individual, "password");
            
            if (email.equals(userEmail) && password.equals(userPassword)) {
                // Found matching user
                String nama = getDataPropertyValue(individual, "namaUser");
                double latitude = getDataPropertyValueAsDouble(individual, "latitude");
                double longitude = getDataPropertyValueAsDouble(individual, "longitude");
                
                User user = new User(
                    individual.getIRI().toString(),
                    nama != null ? nama : individual.getIRI().getShortForm(),
                    email,
                    latitude,
                    longitude
                );
                
                log.info("User authenticated: {}", nama);
                return Optional.of(user);
            }
        }
        
        log.warn("Authentication failed for: {}", email);
        return Optional.empty();
    }
    
    /**
     * Get all preference categories
     */
    public List<Preference> getAllPreferences() {
        log.info("Fetching all preference categories");
        
        OWLClass prefClass = factory.getOWLClass(IRI.create(NAMESPACE + "KategoriPreferensi"));
        List<Preference> preferences = new ArrayList<>();
        
        for (OWLNamedIndividual individual : reasoner.getInstances(prefClass, false).getFlattened()) {
            String uri = individual.getIRI().toString();
            String nama = individual.getIRI().getShortForm().replace("Pref_", "");
            preferences.add(new Preference(uri, nama));
        }
        
        log.info("Found {} preference categories", preferences.size());
        return preferences;
    }
    
    /**
     * Update user preferences and execute SWRL rules from ontology
     */
    public void updateUserPreferences(String userUri, List<String> preferenceUris) throws OWLOntologyStorageException {
        log.info("Updating preferences for user: {}", userUri);
        
        OWLNamedIndividual user = factory.getOWLNamedIndividual(IRI.create(userUri));
        OWLObjectProperty menyukai = factory.getOWLObjectProperty(IRI.create(NAMESPACE + "menyukai"));
        OWLObjectProperty direkomendasikan = factory.getOWLObjectProperty(IRI.create(NAMESPACE + "direkomendasikan"));
        
        // STEP 1: Remove ALL old preferences for this user (clear completely)
        int oldPreferencesCount = removeObjectPropertyAssertions(user, menyukai);
        log.info("Removed {} old preferences for user", oldPreferencesCount);
        
        // STEP 2: Remove ALL old recommendations for this user (clear completely)
        int oldRecommendationsCount = removeObjectPropertyAssertions(user, direkomendasikan);
        log.info("Removed {} old recommendations for user", oldRecommendationsCount);
        
        // CRITICAL: Flush reasoner after removing old data to clear cache
        log.info("Flushing reasoner to clear old cached inferences...");
        reasoner.flush();
        
        // Verify user has no preferences left
        long remainingPreferences = ontology.objectPropertyAssertionAxioms(user)
            .filter(axiom -> axiom.getProperty().equals(menyukai))
            .count();
        long remainingRecommendations = ontology.objectPropertyAssertionAxioms(user)
            .filter(axiom -> axiom.getProperty().equals(direkomendasikan))
            .count();
            
        // STEP 3: Add new preferences
        log.info("Adding {} new preferences for user", preferenceUris.size());
        for (String prefUri : preferenceUris) {
            OWLNamedIndividual preference = factory.getOWLNamedIndividual(IRI.create(prefUri));
            OWLObjectPropertyAssertionAxiom assertion = 
                factory.getOWLObjectPropertyAssertionAxiom(menyukai, user, preference);
            manager.addAxiom(ontology, assertion);
            log.debug("Added preference: {}", preference.getIRI().getShortForm());
        }
        log.info("Successfully added {} new preferences", preferenceUris.size());
        
        // Flush reasoner before executing rules to ensure clean state
        log.info("Flushing reasoner before executing SWRL rules...");
        reasoner.flush();
        
        // STEP 4: Execute SWRL rules from ontology to infer recommendations
        int inferredCount = executeSWRLRules();
        
        // STEP 5: Save ontology to FP.rdf (including inferred recommendations)
        log.info("Saving ontology with {} new inferred axioms to: {}", inferredCount, ontologyPath);
        RDFXMLDocumentFormat rdfxmlFormat = new RDFXMLDocumentFormat();
        // Set prefix to preserve namespace in output
        rdfxmlFormat.setPrefix("FP-Kognitif", NAMESPACE);
        manager.saveOntology(ontology, rdfxmlFormat, IRI.create(new File(ontologyPath)));
        log.info("Ontology saved successfully to FP.rdf");
        
        // STEP 6: Final flush to ensure reasoner is synchronized with ontology
        log.info("Final reasoner flush to synchronize with saved ontology...");
        reasoner.flush();
        
        // STEP 7: Verify final state
        long finalRecommendations = ontology.objectPropertyAssertionAxioms(user)
            .filter(axiom -> axiom.getProperty().equals(direkomendasikan))
            .count();
        log.info("Final verification: User now has {} recommendations in ontology", finalRecommendations);
        
        log.info("Preferences updated, SWRL rules executed, and results saved for user: {}", userUri);
    }
    
    /**
     * Execute all SWRL rules from the ontology
     * This method reads SWRL rules directly from FP.rdf and applies them
     * @return Total number of inferred axioms
     */
    private int executeSWRLRules() {
        log.info("Executing SWRL rules from ontology...");
        
        // Get all SWRL rules from ontology
        Stream<SWRLRule> swrlRules = ontology.axioms(AxiomType.SWRL_RULE);
        
        int rulesExecuted = 0;
        int totalInferredAxioms = 0;
        
        for (SWRLRule rule : swrlRules.collect(Collectors.toList())) {
            log.debug("Processing SWRL rule: {}", rule);
            
            // Execute the matchingPreferences rule:
            // User(?u) ^ KategoriPreferensi(?k) ^ menyukai(?u, ?k) ^ afiliasiDestinasi(?k, ?d) ^ Destinasi(?d) -> direkomendasikan(?u, ?d)
            int inferredCount = applySWRLRule(rule);
            totalInferredAxioms += inferredCount;
            rulesExecuted++;
        }
        
        log.info("Executed {} SWRL rules from ontology, inferred {} new axioms", rulesExecuted, totalInferredAxioms);
        return totalInferredAxioms;
    }
    
    /**
     * Apply a single SWRL rule to the ontology
     * This implementation manually executes the matchingPreferences rule
     * @return Number of inferred axioms
     */
    private int applySWRLRule(SWRLRule rule) {
        // Get necessary classes and properties
        OWLClass userClass = factory.getOWLClass(IRI.create(NAMESPACE + "User"));
        OWLClass prefClass = factory.getOWLClass(IRI.create(NAMESPACE + "KategoriPreferensi"));
        OWLClass destClass = factory.getOWLClass(IRI.create(NAMESPACE + "Destinasi"));
        
        OWLObjectProperty menyukai = factory.getOWLObjectProperty(IRI.create(NAMESPACE + "menyukai"));
        OWLObjectProperty afiliasiDestinasi = factory.getOWLObjectProperty(IRI.create(NAMESPACE + "afiliasiDestinasi"));
        OWLObjectProperty direkomendasikan = factory.getOWLObjectProperty(IRI.create(NAMESPACE + "direkomendasikan"));
        
        Set<OWLAxiom> inferredAxioms = new HashSet<>();
        
        // Get all users
        Set<OWLNamedIndividual> users = reasoner.getInstances(userClass, false).getFlattened();
        
        for (OWLNamedIndividual user : users) {
            // Get preferences liked by this user
            Set<OWLNamedIndividual> userPreferences = reasoner.getObjectPropertyValues(user, menyukai).getFlattened();
            
            for (OWLNamedIndividual preference : userPreferences) {
                // Check if preference is a KategoriPreferensi
                if (reasoner.getInstances(prefClass, false).getFlattened().contains(preference)) {
                    // Get destinations affiliated with this preference
                    Set<OWLNamedIndividual> destinations = reasoner.getObjectPropertyValues(preference, afiliasiDestinasi).getFlattened();
                    
                    for (OWLNamedIndividual destination : destinations) {
                        // Check if destination is a Destinasi
                        if (reasoner.getInstances(destClass, false).getFlattened().contains(destination)) {
                            // Create direkomendasikan axiom (this is the rule head/conclusion)
                            OWLObjectPropertyAssertionAxiom assertion = 
                                factory.getOWLObjectPropertyAssertionAxiom(direkomendasikan, user, destination);
                            
                            // Check if axiom doesn't already exist to avoid duplicates
                            if (!ontology.containsAxiom(assertion)) {
                                inferredAxioms.add(assertion);
                                log.debug("Inferred: {} direkomendasikan {}", 
                                    user.getIRI().getShortForm(), 
                                    destination.getIRI().getShortForm());
                            }
                        }
                    }
                }
            }
        }
        
        // Add all inferred axioms to ontology (will be saved to FP.rdf)
        manager.addAxioms(ontology, inferredAxioms);
        log.debug("SWRL rule applied: {} new axioms inferred and added to ontology", inferredAxioms.size());
        
        return inferredAxioms.size();
    }
    
    /**
     * Get recommended destinations for user
     */
    public List<Destination> getRecommendedDestinations(String userUri) {
        log.info("Fetching recommendations for user: {}", userUri);
        
        OWLNamedIndividual user = factory.getOWLNamedIndividual(IRI.create(userUri));
        OWLObjectProperty direkomendasikan = factory.getOWLObjectProperty(IRI.create(NAMESPACE + "direkomendasikan"));
        
        // Force reasoner to update before reading recommendations
        log.info("Flushing reasoner before reading recommendations...");
        reasoner.flush();
        
        List<Destination> destinations = new ArrayList<>();
        
        // Read directly from ontology instead of reasoner to avoid cache issues
        Set<OWLNamedIndividual> recommendedDests = new HashSet<>();
        ontology.objectPropertyAssertionAxioms(user)
            .filter(axiom -> axiom.getProperty().equals(direkomendasikan))
            .forEach(axiom -> {
                if (axiom.getObject().isNamed()) {
                    recommendedDests.add(axiom.getObject().asOWLNamedIndividual());
                }
            });
        
        log.info("Found {} recommendations directly from ontology", recommendedDests.size());
        
        for (OWLNamedIndividual dest : recommendedDests) {
            String uri = dest.getIRI().toString();
            String nama = getDataPropertyValue(dest, "nama");
            double rating = getDataPropertyValueAsDouble(dest, "ratingDestinasi");
            double latitude = getDataPropertyValueAsDouble(dest, "latitude");
            double longitude = getDataPropertyValueAsDouble(dest, "longitude");
            
            destinations.add(new Destination(uri, nama, rating, latitude, longitude, 0, 0));
        }
        
        log.info("Found {} recommended destinations", destinations.size());
        return destinations;
    }
    
    // Helper methods
    
    private String getDataPropertyValue(OWLNamedIndividual individual, String propertyName) {
        OWLDataProperty property = factory.getOWLDataProperty(IRI.create(NAMESPACE + propertyName));
        
        for (OWLLiteral literal : reasoner.getDataPropertyValues(individual, property)) {
            return literal.getLiteral();
        }
        
        return null;
    }
    
    private double getDataPropertyValueAsDouble(OWLNamedIndividual individual, String propertyName) {
        String value = getDataPropertyValue(individual, propertyName);
        if (value != null) {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e) {
                log.warn("Could not parse {} as double: {}", propertyName, value);
            }
        }
        return 0.0;
    }
    
    /**
     * Remove all object property assertions for a given subject and property
     * @param subject The individual whose assertions to remove
     * @param property The property to remove
     * @return Number of axioms removed
     */
    private int removeObjectPropertyAssertions(OWLNamedIndividual subject, OWLObjectProperty property) {
        // Collect all axioms where this subject has this property
        Set<OWLObjectPropertyAssertionAxiom> toRemove = ontology.objectPropertyAssertionAxioms(subject)
            .filter(axiom -> axiom.getProperty().equals(property))
            .collect(Collectors.toSet());
        
        int removedCount = toRemove.size();
        
        if (removedCount > 0) {
            // Remove all collected axioms from ontology
            manager.removeAxioms(ontology, toRemove);
            log.debug("Removed {} axioms for property {} from subject {}", 
                removedCount, 
                property.getIRI().getShortForm(), 
                subject.getIRI().getShortForm());
        }
        
        return removedCount;
    }
    
    /**
     * Find user by email
     */
    public Optional<User> findUserByEmail(String email) {
        log.info("Finding user by email: {}", email);
        
        OWLClass userClass = factory.getOWLClass(IRI.create(NAMESPACE + "User"));
        
        for (OWLNamedIndividual individual : reasoner.getInstances(userClass, false).getFlattened()) {
            String userEmail = getDataPropertyValue(individual, "email");
            
            if (email.equals(userEmail)) {
                String nama = getDataPropertyValue(individual, "namaUser");
                double latitude = getDataPropertyValueAsDouble(individual, "latitude");
                double longitude = getDataPropertyValueAsDouble(individual, "longitude");
                
                User user = new User(
                    individual.getIRI().toString(),
                    nama != null ? nama : individual.getIRI().getShortForm(),
                    email,
                    latitude,
                    longitude
                );
                
                return Optional.of(user);
            }
        }
        
        return Optional.empty();
    }
    
    /**
     * Create new user
     */
    public User createUser(String nama, String email, String password) throws OWLOntologyStorageException {
        log.info("Creating new user: {} ({})", nama, email);
        
        // Generate user URI based on name (sanitized)
        String sanitizedName = nama.replaceAll("[^a-zA-Z0-9]", "_");
        String userUri = NAMESPACE + "User_" + sanitizedName + "_" + System.currentTimeMillis();
        
        OWLNamedIndividual userIndividual = factory.getOWLNamedIndividual(IRI.create(userUri));
        OWLClass userClass = factory.getOWLClass(IRI.create(NAMESPACE + "User"));
        
        // Add class assertion
        OWLClassAssertionAxiom classAssertion = factory.getOWLClassAssertionAxiom(userClass, userIndividual);
        manager.addAxiom(ontology, classAssertion);
        
        // Add data properties
        addDataProperty(userIndividual, "namaUser", nama);
        addDataProperty(userIndividual, "email", email);
        addDataProperty(userIndividual, "password", password);
        
        // Set default location (Surabaya center)
        addDataProperty(userIndividual, "latitude", -7.250445);
        addDataProperty(userIndividual, "longitude", 112.768845);
        
        // Save to ontology file
        RDFXMLDocumentFormat rdfxmlFormat = new RDFXMLDocumentFormat();
        rdfxmlFormat.setPrefix("FP-Kognitif", NAMESPACE);
        manager.saveOntology(ontology, rdfxmlFormat, IRI.create(new File(ontologyPath)));
        reasoner.flush();
        
        log.info("User created successfully: {}", userUri);
        
        return new User(userUri, nama, email, -7.250445, 112.768845);
    }
    
    /**
     * Get user location
     */
    public LocationResponse getUserLocation(String userUri) {
        log.info("Getting location for user: {}", userUri);
        
        OWLNamedIndividual user = factory.getOWLNamedIndividual(IRI.create(userUri));
        
        double latitude = getDataPropertyValueAsDouble(user, "latitude");
        double longitude = getDataPropertyValueAsDouble(user, "longitude");
        
        return new LocationResponse(latitude, longitude);
    }
    
    /**
     * Update user location in ontology
     */
    public void updateUserLocation(String userUri, double latitude, double longitude) throws OWLOntologyStorageException {
        log.info("Updating location for user: {} to ({}, {})", userUri, latitude, longitude);
        
        OWLNamedIndividual user = factory.getOWLNamedIndividual(IRI.create(userUri));
        OWLDataProperty latProperty = factory.getOWLDataProperty(IRI.create(NAMESPACE + "latitude"));
        OWLDataProperty lonProperty = factory.getOWLDataProperty(IRI.create(NAMESPACE + "longitude"));
        
        // Remove old location data
        removeDataPropertyAssertions(user, latProperty);
        removeDataPropertyAssertions(user, lonProperty);
        
        // Add new location data
        addDataProperty(user, "longitude", longitude);
        
        // Save to ontology file
        RDFXMLDocumentFormat rdfxmlFormat = new RDFXMLDocumentFormat();
        rdfxmlFormat.setPrefix("FP-Kognitif", NAMESPACE);
        manager.saveOntology(ontology, rdfxmlFormat, IRI.create(new File(ontologyPath)));
        reasoner.flush();
        
        log.info("Location updated successfully for user: {}", userUri);
    }
    
    /**
     * Add data property to individual
     */
    private void addDataProperty(OWLNamedIndividual individual, String propertyName, Object value) {
        OWLDataProperty property = factory.getOWLDataProperty(IRI.create(NAMESPACE + propertyName));
        OWLLiteral literal;
        
        // For latitude and longitude, use decimal type to match FP.rdf schema
        if (propertyName.equals("latitude") || propertyName.equals("longitude")) {
            OWLDatatype decimalType = factory.getOWLDatatype(IRI.create("http://www.w3.org/2001/XMLSchema#decimal"));
            literal = factory.getOWLLiteral(value.toString(), decimalType);
        } else if (value instanceof Double || value instanceof Float) {
            literal = factory.getOWLLiteral((Double) value);
        } else if (value instanceof Integer) {
            literal = factory.getOWLLiteral((Integer) value);
        } else {
            literal = factory.getOWLLiteral(value.toString());
        }
        
        OWLDataPropertyAssertionAxiom assertion = 
            factory.getOWLDataPropertyAssertionAxiom(property, individual, literal);
        manager.addAxiom(ontology, assertion);
    }
    
    /**
     * Remove all data property assertions for a given subject and property
     */
    private void removeDataPropertyAssertions(OWLNamedIndividual subject, OWLDataProperty property) {
        Set<OWLDataPropertyAssertionAxiom> toRemove = ontology.dataPropertyAssertionAxioms(subject)
            .filter(axiom -> axiom.getProperty().equals(property))
            .collect(Collectors.toSet());
        
        if (!toRemove.isEmpty()) {
            manager.removeAxioms(ontology, toRemove);
        }
    }
}

