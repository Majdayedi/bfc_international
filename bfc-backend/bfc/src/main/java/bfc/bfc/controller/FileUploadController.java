package bfc.bfc.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/upload")
public class FileUploadController {

    private static final long MAX_SIZE = 5 * 1024 * 1024; // 5 MB
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".png", ".jpg", ".jpeg", ".webp", ".gif", ".pdf"
    );

    @Value("${app.file.upload-dir:uploads}")
    private String uploadDir;

    @PostMapping
    public ResponseEntity<Map<String, String>> uploadFile(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "File is empty"));
        }
        if (file.getSize() > MAX_SIZE) {
            return ResponseEntity.badRequest().body(Map.of("error", "File too large (max 5MB)"));
        }

        String originalFilename = file.getOriginalFilename();
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase();
        }
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return ResponseEntity.badRequest().body(Map.of("error", "File type not allowed"));
        }

        // Server-side content check via content type + magic bytes
        String contentType = file.getContentType();
        if (contentType == null || !isAllowedContentType(contentType, extension)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid file content"));
        }

        // Validate magic bytes to prevent spoofed file types
        if (!matchesMagicBytes(file, extension)) {
            return ResponseEntity.badRequest().body(Map.of("error", "File content does not match declared type"));
        }

        try {
            // Determine subdirectory based on file type
            String subDir = "files";
            if (contentType.startsWith("image/")) {
                subDir = "team";
            } else if (contentType.equals("application/pdf")) {
                subDir = "cv";
            }

            Path uploadPath = Paths.get(uploadDir, subDir);
            Files.createDirectories(uploadPath);

            // Generate unique filename
            String uniqueFilename = UUID.randomUUID().toString() + extension;

            Path filePath = uploadPath.resolve(uniqueFilename);
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            String fileUrl = "/uploads/" + subDir + "/" + uniqueFilename;
            return ResponseEntity.ok(Map.of(
                    "url", fileUrl,
                    "filename", originalFilename != null ? originalFilename : uniqueFilename
            ));
        } catch (IOException e) {
            return ResponseEntity.internalServerError().body(Map.of("error", "Could not upload file: " + e.getMessage()));
        }
    }

    private boolean isAllowedContentType(String contentType, String extension) {
        // Basic mapping check
        if (extension.equals(".pdf")) return contentType.equals("application/pdf");
        if (Set.of(".png", ".jpg", ".jpeg", ".webp", ".gif").contains(extension)) {
            return contentType.startsWith("image/");
        }
        return false;
    }

    /**
     * Validate file content by checking magic bytes against the declared extension.
     * Prevents uploading malicious files with spoofed extensions.
     */
    private boolean matchesMagicBytes(MultipartFile file, String extension) {
        try (java.io.InputStream is = file.getInputStream()) {
            byte[] header = new byte[8];
            int read = is.read(header);
            if (read < 4) return false;

            switch (extension) {
                case ".png":
                    return read >= 8 && header[0] == (byte) 0x89 && header[1] == 0x50
                            && header[2] == 0x4E && header[3] == 0x47;
                case ".jpg":
                case ".jpeg":
                    return header[0] == (byte) 0xFF && header[1] == (byte) 0xD8
                            && header[2] == (byte) 0xFF;
                case ".gif":
                    return header[0] == 'G' && header[1] == 'I' && header[2] == 'F' && header[3] == '8';
                case ".webp":
                    return read >= 12 && header[0] == 'R' && header[1] == 'I'
                            && header[2] == 'F' && header[3] == 'F'
                            && header[8] == 'W' && header[9] == 'E'
                            && header[10] == 'B' && header[11] == 'P';
                case ".pdf":
                    return header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F';
                default:
                    return false;
            }
        } catch (IOException e) {
            return false;
        }
    }
}