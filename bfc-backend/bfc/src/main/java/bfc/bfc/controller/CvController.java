package bfc.bfc.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@RestController
@RequestMapping("/api/cv")
public class CvController {

    @Value("${app.file.upload-dir:uploads}")
    private String uploadDir;

    @GetMapping("/download")
    public ResponseEntity<Resource> download(@RequestParam("file") String filename,
                                           Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }

        // Block path traversal and directory separators
        if (filename == null || filename.isBlank()
                || filename.contains("..") || filename.contains("/") || filename.contains("\\")
                || filename.contains("\0")) {
            return ResponseEntity.badRequest().build();
        }

        Path cvDir = Paths.get(uploadDir, "cv").toAbsolutePath().normalize();
        Path filePath = cvDir.resolve(filename).normalize();

        // Ensure resolved path stays inside cv directory
        if (!filePath.startsWith(cvDir)) {
            return ResponseEntity.badRequest().build();
        }

        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            return ResponseEntity.notFound().build();
        }

        Resource resource = new FileSystemResource(filePath);
        String contentType = "application/pdf";
        try {
            String detected = Files.probeContentType(filePath);
            if (detected != null) {
                contentType = detected;
            }
        } catch (IOException ignored) {
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(resource);
    }
}