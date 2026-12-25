package bfc.bfc.controllers;

import bfc.bfc.entities.Representative;
import bfc.bfc.repositories.RepresentativeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.Optional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api/representatives")
public class RepresentativeController {

    @Autowired
    private RepresentativeRepository representativeRepository;

    @GetMapping
    public List<Representative> getAllRepresentatives() {
        return representativeRepository.findAll();
    }

    private static final Logger log = LoggerFactory.getLogger(RepresentativeController.class);

    @GetMapping("/local")
    public ResponseEntity<Representative> getLocalRepresentative(HttpServletRequest request) {
        String clientIp = request.getHeader("X-Real-IP");
        if (clientIp == null || clientIp.isBlank()) {
            clientIp = request.getRemoteAddr();
        }
        if (clientIp == null || clientIp.isBlank()) {
            return ResponseEntity.notFound().build();
        }

        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://ipapi.co/" + clientIp + "/json/"))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("ipapi.co returned status {} for IP {}", response.statusCode(), clientIp);
                return ResponseEntity.notFound().build();
            }
            ObjectMapper mapper = new ObjectMapper();
            JsonNode json = mapper.readTree(response.body());
            String country = json.path("country_name").asText(null);
            if (country == null || country.isBlank()) {
                return ResponseEntity.notFound().build();
            }
            return representativeRepository.findByCountry(country)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (Exception e) {
            log.warn("Failed to resolve local representative for IP {}: {}", clientIp, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/by-country/{country}")
    public ResponseEntity<Representative> getRepresentativeByCountry(@PathVariable String country) {
        return representativeRepository.findByCountry(country)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{idOrSlug}")
    public ResponseEntity<Representative> getRepresentative(@PathVariable String idOrSlug) {
        try {
            Long id = Long.parseLong(idOrSlug);
            Optional<Representative> repById = representativeRepository.findById(id);
            if (repById.isPresent()) {
                return ResponseEntity.ok(repById.get());
            }
        } catch (NumberFormatException e) {
            // It's not a number, try by slug
        }
        
        Optional<Representative> repBySlug = representativeRepository.findBySlug(idOrSlug);
        return repBySlug.map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public Representative createRepresentative(@RequestBody Representative representative) {
        return representativeRepository.save(representative);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Representative> updateRepresentative(@PathVariable Long id, @RequestBody Representative representativeDetails) {
        return representativeRepository.findById(id)
                .map(existingRep -> {
                    existingRep.setSlug(representativeDetails.getSlug());
                    existingRep.setTitle(representativeDetails.getTitle());
                    existingRep.setSubtitle(representativeDetails.getSubtitle());
                    existingRep.setDescription(representativeDetails.getDescription());
                    existingRep.setLocation(representativeDetails.getLocation());
                    existingRep.setTitleFr(representativeDetails.getTitleFr());
                    existingRep.setTitleAr(representativeDetails.getTitleAr());
                    existingRep.setSubtitleFr(representativeDetails.getSubtitleFr());
                    existingRep.setSubtitleAr(representativeDetails.getSubtitleAr());
                    existingRep.setDescriptionFr(representativeDetails.getDescriptionFr());
                    existingRep.setDescriptionAr(representativeDetails.getDescriptionAr());
                    existingRep.setLocationFr(representativeDetails.getLocationFr());
                    existingRep.setLocationAr(representativeDetails.getLocationAr());
                    existingRep.setManager(representativeDetails.getManager());
                    existingRep.setGlobeMarkerTop(representativeDetails.getGlobeMarkerTop());
                    existingRep.setGlobeMarkerLeft(representativeDetails.getGlobeMarkerLeft());
                    existingRep.setGlobeViewRotateY(representativeDetails.getGlobeViewRotateY());
                    existingRep.setGlobeViewMapX(representativeDetails.getGlobeViewMapX());
                    existingRep.setFlagIconUrl(representativeDetails.getFlagIconUrl());
                    existingRep.setImageUrl(representativeDetails.getImageUrl());
                    existingRep.setProjectCountries(representativeDetails.getProjectCountries());
                    existingRep.setFallbackCountries(representativeDetails.getFallbackCountries());
                    return ResponseEntity.ok(representativeRepository.save(existingRep));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRepresentative(@PathVariable Long id) {
        if (representativeRepository.existsById(id)) {
            representativeRepository.deleteById(id);
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.notFound().build();
    }
}
