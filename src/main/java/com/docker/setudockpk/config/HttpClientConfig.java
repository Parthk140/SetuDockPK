package com.docker.setudockpk.config;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableAutoConfiguration(exclude = {
    HttpClientAutoConfiguration.class,
    org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration.class
})
public class HttpClientConfig {
    // This configuration disables Spring Boot's HTTP client and REST client auto-configuration
    // to prevent conflicts with our Docker Java HTTP client setup
}
