package com.triageiq.security;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PublicPageController {
    @GetMapping({
            "/signup",
            "/signup/company",
            "/signup/{workspaceSlug}",
            "/verify-email",
            "/accept-invitation",
            "/reset-password"
    })
    public String authPage() {
        return "forward:/index.html";
    }
}
