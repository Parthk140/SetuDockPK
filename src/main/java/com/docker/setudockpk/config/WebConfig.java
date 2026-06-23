package com.docker.setudockpk.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Serve Angular static files
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .setCachePeriod(3600); // Cache for 1 hour
        
        // Serve Angular assets
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/");
        
        // Serve Angular index.html for all routes (SPA routing)
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // Forward all non-API routes to Angular index.html
        registry.addViewController("/")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/dashboard")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/containers")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/settings")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/ai")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/files")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/logs")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/cpu")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/ide")
                .setViewName("forward:/index.html");
        
        registry.addViewController("/export-import")
                .setViewName("forward:/index.html");
    }
}
