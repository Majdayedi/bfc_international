package bfc.bfc.controller;

import bfc.bfc.entities.Article;
import bfc.bfc.entities.ServicePage;
import bfc.bfc.entities.Course;
import bfc.bfc.entities.Project;
import bfc.bfc.entities.Representative;
import bfc.bfc.repository.ArticleRepository;
import bfc.bfc.repository.ProjectRepository;
import bfc.bfc.repositories.ServicePageRepository;
import bfc.bfc.repositories.RepresentativeRepository;
import bfc.bfc.repositories.CourseRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared SEO injection logic for all page types.
 * Strips default Open Graph / Twitter / title / description / canonical tags
 * from the built index.html before injecting page-specific tags — prevents duplicates.
 */
@RestController
public class ArticleSeoController {

    private static final Logger log = LoggerFactory.getLogger(ArticleSeoController.class);

    // --- Repositories ---
    private final ArticleRepository articleRepository;
    private final ServicePageRepository servicePageRepository;
    private final ProjectRepository projectRepository;
    private final RepresentativeRepository representativeRepository;
    private final CourseRepository courseRepository;

    @Value("${frontend.page.url:http://frontend/index.html}")
    private String frontendPageUrl;

    @Value("${app.site.base-url:https://internationalbfc.com}")
    private String siteBaseUrl;

    public ArticleSeoController(ArticleRepository articleRepository,
                                ServicePageRepository servicePageRepository,
                                ProjectRepository projectRepository,
                                RepresentativeRepository representativeRepository,
                                CourseRepository courseRepository) {
        this.articleRepository = articleRepository;
        this.servicePageRepository = servicePageRepository;
        this.projectRepository = projectRepository;
        this.representativeRepository = representativeRepository;
        this.courseRepository = courseRepository;
    }

    // ----------------------------------------------------
    //  Shared: fetch built index.html with fallback logging
    // ----------------------------------------------------
    private String fetchIndexHtml() {
        String html;
        String loc = frontendPageUrl.trim();
        boolean localFallback = false;

        if (loc.startsWith("http://") || loc.startsWith("https://")) {
            try {
                java.net.URI uri = new java.net.URI(loc);
                java.net.http.HttpClient client = java.net.http.HttpClient.newHttpClient();
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder(uri).GET().build();
                java.net.http.HttpResponse<String> response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
                html = response.body();
            } catch (Exception e) {
                localFallback = true;
                html = loadLocalIndex();
            }
        } else {
            localFallback = true;
            html = loadLocalIndex();
        }
        if (localFallback) log.warn("SEO: local index.html fallback used (frontend.page.url={})", frontendPageUrl);
        return html;
    }

    private String loadLocalIndex() {
        String[] candidates = { "bfc-front/dist/index.html", "../bfc-front/dist/index.html", "../../bfc-front/dist/index.html" };
        for (String c : candidates) {
            Path p = Path.of(c);
            if (Files.exists(p)) {
                try {
                    return Files.readString(p, StandardCharsets.UTF_8);
                } catch (IOException ex) {
                    // continue to next candidate
                }
            }
        }
        return defaultIndexHtml();
    }

    private String defaultIndexHtml() {
        return "<!DOCTYPE html>\n" +
                "<html lang=\"en\">\n" +
                "<head>\n" +
                "    <meta charset=\"UTF-8\">\n" +
                "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                "    <title>BFC – Consulting &amp; Innovation</title>\n" +
                "    <meta name=\"description\" content=\"BFC Group - Consulting and Innovation. Excellence &amp; Integrity in digital transformation, strategy, and organizational development across Africa.\">\n" +
                "    <meta property=\"og:title\" content=\"BFC – Consulting &amp; Innovation\">\n" +
                "    <meta property=\"og:description\" content=\"BFC Group - Excellence &amp; Integrity. Building the future of the region through strategic consulting and innovation.\">\n" +
                "    <meta property=\"og:image\" content=\"/assets/bfc-BlEvZzO-.jpg\">\n" +
                "    <meta property=\"og:image:width\" content=\"1200\">\n" +
                "    <meta property=\"og:image:height\" content=\"630\">\n" +
                "    <meta property=\"og:type\" content=\"website\">\n" +
                "    <meta name=\"twitter:card\" content=\"summary_large_image\">\n" +
                "    <meta name=\"twitter:image\" content=\"/assets/bfc-BlEvZzO-.jpg\">\n" +
                "    <meta name=\"twitter:title\" content=\"BFC – Consulting &amp; Innovation\">\n" +
                "    <meta name=\"twitter:description\" content=\"Excellence &amp; Integrity. Building the future of the region.\">\n" +
                "</head>\n<body><div id=\"root\"></div></body>\n</html>";
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String fullImageUrl(String url) {
        if (url == null || url.isBlank()) return siteBaseUrl + "/assets/bfc-BlEvZzO-.jpg";
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        if (url.startsWith("/")) return siteBaseUrl + url;
        return siteBaseUrl + "/" + url;
    }

    private static String stripDefaultSeoTags(String html) {
        html = html.replaceAll("(?s)<meta[^>]*property=\"og:[^\"]*\"[^>]*>", "");
        html = html.replaceAll("(?s)<meta[^>]*name=\"twitter:[^\"]*\"[^>]*>", "");
        html = html.replaceAll("(?s)<title>[^<]*</title>", "");
        html = html.replaceAll("(?s)<meta[^>]*name=\"description\"[^>]*>", "");
        html = html.replaceAll("(?s)<link[^>]*rel=\"canonical\"[^>]*>", "");
        html = html.replaceAll("(?s)<script[^>]*type=\"application/ld\\+json\"[^>]*>.*?</script>", "");
        html = html.replaceAll("(?s)<meta[^>]*name=\"robots\"[^>]*>", "");
        return html;
    }

    private String injectSeoMeta(String html, String title, String description,
                                String canonicalUrl,
                                String ogTitle, String ogDescription, String ogImage,
                                String twitterTitle, String twitterDescription, String twitterImage,
                                String jsonLd) {
        html = stripDefaultSeoTags(html);

        StringBuilder meta = new StringBuilder();
        meta.append("<title>").append(escapeHtml(title)).append("</title>\n");
        meta.append("<meta name=\"description\" content=\"").append(escapeHtml(description)).append("\">\n");
        meta.append("<link rel=\"canonical\" href=\"").append(escapeHtml(canonicalUrl)).append("\">\n");
        meta.append("<meta property=\"og:title\" content=\"").append(escapeHtml(ogTitle)).append("\">\n");
        meta.append("<meta property=\"og:description\" content=\"").append(escapeHtml(ogDescription)).append("\">\n");
        meta.append("<meta property=\"og:image\" content=\"").append(escapeHtml(fullImageUrl(ogImage))).append("\">\n");
        meta.append("<meta name=\"twitter:card\" content=\"summary_large_image\">\n");
        meta.append("<meta name=\"twitter:title\" content=\"").append(escapeHtml(twitterTitle)).append("\">\n");
        meta.append("<meta name=\"twitter:description\" content=\"").append(escapeHtml(twitterDescription)).append("\">\n");
        if (twitterImage != null && !twitterImage.isBlank()) {
            meta.append("<meta name=\"twitter:image\" content=\"").append(escapeHtml(fullImageUrl(twitterImage))).append("\">\n");
        }
        if (jsonLd != null && !jsonLd.isBlank()) {
            meta.append("<script type=\"application/ld+json\">").append(jsonLd).append("</script>\n");
        }

        int idx = html.indexOf("</head>");
        if (idx > 0) {
            html = html.substring(0, idx) + meta.toString() + "\n" + html.substring(idx);
        } else {
            html = html + "\n" + meta.toString();
        }
        return html;
    }

    private String injectNoindex(String html) {
        html = stripDefaultSeoTags(html);
        StringBuilder meta = new StringBuilder();
        meta.append("<meta name=\"robots\" content=\"noindex, nofollow\">\n");
        int idx = html.indexOf("</head>");
        if (idx > 0) {
            html = html.substring(0, idx) + meta.toString() + "\n" + html.substring(idx);
        } else {
            html = html + "\n" + meta.toString();
        }
        return html;
    }

    private String jsonLd(String type, String name, String description, String url, String image) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"@context\":\"https://schema.org\",");
        sb.append("\"@type\":\"").append(type).append("\",");
        sb.append("\"name\":\"").append(escapeJson(name)).append("\",");
        sb.append("\"description\":\"").append(escapeJson(description)).append("\",");
        sb.append("\"url\":\"").append(escapeJson(url)).append("\"");
        if (image != null && !image.isBlank()) {
            sb.append(",\"image\":\"").append(escapeJson(fullImageUrl(image))).append("\"");
        }
        sb.append("}");
        return sb.toString();
    }

    private static String escapeJson(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    // ----------------------------------------------------
    //  Controllers – each fetches its entity, builds SEO data, calls injectSeoMeta
    // ----------------------------------------------------

    // ---------- Articles ----------
    @GetMapping(value = "/articles/{slug}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> articlePage(@PathVariable String slug) {
        Article article = articleRepository.findBySlug(slug).orElse(null);
        if (article == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h1>404 Not Found</h1>");
        }
        String html = fetchIndexHtml();
        String description = article.getSummary();
        if (description == null || description.isBlank()) description = article.getSubtitle();
        if (description == null || description.isBlank()) description = article.getTitle();
        String image = article.getHeroImage();
        String url = siteBaseUrl + "/articles/" + article.getSlug();
        String ld = jsonLd("Article", article.getTitle(), description, url, image);
        html = injectSeoMeta(html,
                article.getTitle(),
                description,
                url,
                article.getTitle(),
                description,
                image,
                article.getTitle(),
                description,
                image,
                ld);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- Services ----------
    @GetMapping(value = "/services/{serviceId}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> servicePage(@PathVariable String serviceId) {
        ServicePage page = servicePageRepository.findBySlug(serviceId).orElse(null);
        if (page == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h1>404 Not Found</h1>");
        }
        String html = fetchIndexHtml();
        String description = page.getDescription();
        if (description == null || description.isBlank()) description = page.getSubtitle();
        if (description == null || description.isBlank()) description = page.getTitle();
        String url = siteBaseUrl + "/services/" + page.getSlug();
        String ld = jsonLd("Service", page.getTitle(), description, url, null);
        html = injectSeoMeta(html,
                page.getTitle(),
                description,
                url,
                page.getTitle(),
                description,
                "/assets/bfc-BlEvZzO-.jpg",
                page.getTitle(),
                description,
                "/assets/bfc-BlEvZzO-.jpg",
                ld);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- Courses ----------
    @GetMapping(value = "/course/{title}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> coursePage(@PathVariable String title) {
        Course course = courseRepository.findByTitle(title).orElse(null);
        if (course == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h1>404 Not Found</h1>");
        }
        String html = fetchIndexHtml();
        String description = course.getDescription();
        if (description == null || description.isBlank()) description = course.getTitle();
        String image = course.getLogo();
        String url = siteBaseUrl + "/course/" + course.getTitle();
        String ld = jsonLd("Course", course.getTitle(), description, url, image);
        html = injectSeoMeta(html,
                course.getTitle(),
                description,
                url,
                course.getTitle(),
                description,
                image,
                course.getTitle(),
                description,
                image,
                ld);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- Projects ----------
    @GetMapping(value = "/who-we-are/our-projects/{projectId}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> projectPage(@PathVariable Long projectId) {
        Project project = projectRepository.findById(projectId).orElse(null);
        if (project == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h1>404 Not Found</h1>");
        }
        String html = fetchIndexHtml();
        String description = project.getDescription();
        if (description == null || description.isBlank()) description = project.getTitle();
        String image = project.getImageUrl();
        String url = siteBaseUrl + "/who-we-are/our-projects/" + project.getId();
        String ld = jsonLd("CreativeWork", project.getTitle(), description, url, image);
        html = injectSeoMeta(html,
                project.getTitle(),
                description,
                url,
                project.getTitle(),
                description,
                image,
                project.getTitle(),
                description,
                image,
                ld);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- Representatives ----------
    @GetMapping(value = "/representatives/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> representativePage(@PathVariable String id) {
        Representative rep = representativeRepository.findBySlug(id).orElse(null);
        if (rep == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h1>404 Not Found</h1>");
        }
        String html = fetchIndexHtml();
        String description = rep.getDescription();
        if (description == null || description.isBlank()) description = rep.getSubtitle();
        if (description == null || description.isBlank()) description = rep.getTitle();
        String image = rep.getFlagIconUrl();
        String url = siteBaseUrl + "/representatives/" + rep.getSlug();
        String ld = jsonLd("Organization", rep.getTitle(), description, url, image);
        html = injectSeoMeta(html,
                rep.getTitle(),
                description,
                url,
                rep.getTitle(),
                description,
                image,
                rep.getTitle(),
                description,
                image,
                ld);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- Static pages ----------
    private static final Map<String, String[]> STATIC_PAGE_SEO = Map.of(
        "/", new String[]{ "BFC – Consulting & Innovation", "BFC Group - Consulting and Innovation. Excellence & Integrity in digital transformation, strategy, and organizational development across Africa.", "/", "BFC – Consulting & Innovation", "BFC Group - Excellence & Integrity. Building the future of the region through strategic consulting and innovation.", "/assets/bfc-BlEvZzO-.jpg", "Organization" },
        "/who-we-are/our-articles", new String[]{ "Articles - BFC", "BFC articles on digital transformation, strategy, and organizational development.", "/who-we-are/our-articles", "Articles - BFC", "BFC articles on digital transformation and strategy.", "/assets/bfc-BlEvZzO-.jpg", "CollectionPage" },
        "/who-we-are/about-us", new String[]{ "About BFC", "BFC Group - About us. Learn about our history, team, and mission.", "/who-we-are/about-us", "About BFC", "BFC Group - About our organization.", "/assets/bfc-BlEvZzO-.jpg", "AboutPage" },
        "/who-we-are/our-projects", new String[]{ "Our Projects - BFC", "BFC Group - Our projects. Explore our portfolio of development projects.", "/who-we-are/our-projects", "Our Projects - BFC", "BFC Group - Our project portfolio.", "/assets/bfc-BlEvZzO-.jpg", "CollectionPage" },
        "/who-we-are/history", new String[]{ "History - BFC", "BFC Group - Our history and milestones.", "/who-we-are/history", "History - BFC", "BFC Group - Historical overview.", "/assets/bfc-BlEvZzO-.jpg", "AboutPage" },
        "/contact", new String[]{ "Contact - BFC", "BFC Group - Contact information and form.", "/contact", "Contact - BFC", "BFC Group - Get in touch.", "/assets/bfc-BlEvZzO-.jpg", "ContactPage" },
        "/enroll", new String[]{ "Enroll - BFC", "BFC Group - Enrollment form.", "/enroll", "Enroll - BFC", "BFC Group - Apply for our programs.", "/assets/bfc-BlEvZzO-.jpg", "WebPage" },
        "/standard-training", new String[]{ "Standard Training - BFC", "BFC Group - Standard training programs.", "/standard-training", "Standard Training - BFC", "BFC Group - Training programs.", "/assets/bfc-BlEvZzO-.jpg", "WebPage" }
    );

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> homePage() {
        return serveStaticPage("/");
    }

    @GetMapping(value = "/enroll", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> enrollPage() {
        return serveStaticPage("/enroll");
    }

    @GetMapping(value = "/standard-training", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> standardTrainingPage() {
        return serveStaticPage("/standard-training");
    }

    @GetMapping(value = "/who-we-are/our-articles", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> ourArticlesPage() {
        return serveStaticPage("/who-we-are/our-articles");
    }

    @GetMapping(value = "/who-we-are/about-us", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> aboutUsPage() {
        return serveStaticPage("/who-we-are/about-us");
    }

    @GetMapping(value = "/who-we-are/our-projects", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> ourProjectsPage() {
        return serveStaticPage("/who-we-are/our-projects");
    }

    @GetMapping(value = "/who-we-are/history", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> historyPage() {
        return serveStaticPage("/who-we-are/history");
    }

    @GetMapping(value = "/contact", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> contactPage() {
        return serveStaticPage("/contact");
    }

    private ResponseEntity<String> serveStaticPage(String path) {
        String[] info = STATIC_PAGE_SEO.get(path);
        if (info == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<h1>404 Not Found</h1>");
        }
        String html = fetchIndexHtml();
        String title = info[0];
        String description = info[1];
        String canonical = siteBaseUrl + info[2];
        String ogTitle = info[3];
        String ogDescription = info[4];
        String ogImage = info[5];
        String jsonLdType = info[6];
        String ld = jsonLd(jsonLdType, title, description, canonical, ogImage);
        html = injectSeoMeta(html, title, description, canonical, ogTitle, ogDescription, ogImage, title, description, ogImage, ld);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- Private pages (noindex) ----------
    @GetMapping(value = "/login", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> loginPage() {
        String html = fetchIndexHtml();
        html = injectNoindex(html);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    @GetMapping(value = "/admin", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> adminPage() {
        String html = fetchIndexHtml();
        html = injectNoindex(html);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    @GetMapping(value = "/compliance-composer", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> complianceComposerPage() {
        String html = fetchIndexHtml();
        html = injectNoindex(html);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    @GetMapping(value = "/article-builder", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> articleBuilderPage() {
        String html = fetchIndexHtml();
        html = injectNoindex(html);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    @GetMapping(value = "/project-builder", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> projectBuilderPage() {
        String html = fetchIndexHtml();
        html = injectNoindex(html);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    // ---------- bfc-academy redirect ----------
    @GetMapping(value = "/bfc-academy", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> bfcAcademyRedirect() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .header("Location", "/standard-training")
                .contentType(MediaType.TEXT_HTML)
                .body("<h1>302 Found</h1>");
    }

    // ---------- Unknown address → 404 ----------
    // This catch-all ensures any unmatched path returns 404
    // Note: Spring Boot handles this via the default error handler
}