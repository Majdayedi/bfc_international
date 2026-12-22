package bfc.bfc.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RobotsTxtController {

    @GetMapping("/robots.txt")
    public String robotsTxt() {
        return "User-agent: *\nAllow: /\nSitemap: https://internationalbfc.com/sitemap.xml\n";
    }
}