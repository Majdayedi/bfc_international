package bfc.bfc.controller;

import bfc.bfc.entities.Article;
import bfc.bfc.entities.Course;
import bfc.bfc.entities.Project;
import bfc.bfc.entities.Representative;
import bfc.bfc.entities.ServicePage;
import bfc.bfc.repository.ArticleRepository;
import bfc.bfc.repository.ProjectRepository;
import bfc.bfc.repositories.CourseRepository;
import bfc.bfc.repositories.RepresentativeRepository;
import bfc.bfc.repositories.ServicePageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SitemapController {

    private final ArticleRepository articleRepository;
    private final CourseRepository courseRepository;
    private final ProjectRepository projectRepository;
    private final RepresentativeRepository representativeRepository;
    private final ServicePageRepository servicePageRepository;

    @Value("${app.site.base-url:https://internationalbfc.com}")
    private String baseUrl;

    public SitemapController(ArticleRepository articleRepository,
                             CourseRepository courseRepository,
                             ProjectRepository projectRepository,
                             RepresentativeRepository representativeRepository,
                             ServicePageRepository servicePageRepository) {
        this.articleRepository = articleRepository;
        this.courseRepository = courseRepository;
        this.projectRepository = projectRepository;
        this.representativeRepository = representativeRepository;
        this.servicePageRepository = servicePageRepository;
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemapXml() {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

        // Static pages - no lastmod (no real date available)
        addUrl(sb, baseUrl + "/", null, "weekly", "1.0");
        addUrl(sb, baseUrl + "/who-we-are/about-us", null, "monthly", "0.8");
        addUrl(sb, baseUrl + "/who-we-are/our-articles", null, "weekly", "0.8");
        addUrl(sb, baseUrl + "/who-we-are/our-projects", null, "weekly", "0.8");
        addUrl(sb, baseUrl + "/who-we-are/history", null, "monthly", "0.6");
        addUrl(sb, baseUrl + "/contact", null, "monthly", "0.7");
        addUrl(sb, baseUrl + "/standard-training", null, "weekly", "0.8");
        addUrl(sb, baseUrl + "/enroll", null, "monthly", "0.6");

        // Articles from database - use publishDate if available
        articleRepository.findAll().forEach(article -> {
            String articleUrl = baseUrl + "/articles/" + article.getSlug();
            addUrl(sb, articleUrl, article.getPublishDate(), "monthly", "0.7");
        });

        // Services from database - no real date available
        servicePageRepository.findAll().forEach(page -> {
            String serviceUrl = baseUrl + "/services/" + page.getSlug();
            addUrl(sb, serviceUrl, null, "monthly", "0.7");
        });

        // Courses from database - use year if available
        courseRepository.findAll().forEach(course -> {
            String courseUrl = baseUrl + "/course/" + course.getTitle()
                    .replace(" ", "%20");
            addUrl(sb, courseUrl, course.getYear(), "monthly", "0.7");
        });

        // Representatives from database - no real date available
        representativeRepository.findAll().forEach(rep -> {
            String repUrl = baseUrl + "/representatives/" + rep.getSlug();
            addUrl(sb, repUrl, null, "monthly", "0.6");
        });

        // Projects from database - use startDate if available
        projectRepository.findAll().forEach(project -> {
            String projectUrl = baseUrl + "/who-we-are/our-projects/" + project.getId();
            addUrl(sb, projectUrl, project.getStartDate(), "monthly", "0.5");
        });

        sb.append("</urlset>\n");
        return sb.toString();
    }

    private void addUrl(StringBuilder sb, String url, String lastmod, String changefreq, String priority) {
        sb.append("  <url>\n");
        sb.append("    <loc>");
        sb.append(url.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;"));
        sb.append("</loc>\n");
        if (lastmod != null && !lastmod.isBlank()) {
            sb.append("    <lastmod>");
            sb.append(lastmod);
            sb.append("</lastmod>\n");
        }
        sb.append("    <changefreq>");
        sb.append(changefreq);
        sb.append("</changefreq>\n");
        sb.append("    <priority>");
        sb.append(priority);
        sb.append("</priority>\n");
        sb.append("  </url>\n");
    }
}