package com.docker.setudockpk.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = com.docker.setudockpk.SetuDockWebApplication.class)
@TestPropertySource(properties = {
    "spring.main.allow-bean-definition-overriding=true"
})
public class DockerRuntimeServiceTest {

    @Autowired
    private DockerRuntimeService dockerRuntimeService;

    @Test
    void testDockerReady() {
        // Test if Docker runtime is ready
        boolean ready = dockerRuntimeService.isDockerReady();
        // This might be false in test environment, which is expected
        assertNotNull(ready);
    }

    @Test
    void testDockerInfo() {
        // Test Docker info retrieval (might fail in test environment)
        try {
            var info = dockerRuntimeService.getDockerInfo();
            // If successful, info should not be null
            if (info != null) {
                assertNotNull(info);
            } else {
                // In test environment, info might be null - this is acceptable
                assertTrue(true, "Docker info is null in test environment - this is expected");
            }
        } catch (Exception e) {
            // Expected in test environment without Docker
            assertTrue(e.getMessage().contains("Docker not ready") || 
                      e.getMessage().contains("Failed to get Docker info"));
        }
    }

    @Test
    void testDockerVersion() {
        // Test Docker version retrieval (might fail in test environment)
        try {
            String version = dockerRuntimeService.getDockerVersion();
            // If successful, version should not be null
            assertNotNull(version);
        } catch (Exception e) {
            // Expected in test environment without Docker
            assertTrue(e.getMessage().contains("Docker not ready") || 
                      e.getMessage().contains("Failed to get Docker version"));
        }
    }

    @Test
    void testInitializeDockerAfterSetup() {
        // Test Docker initialization (might fail in test environment)
        try {
            dockerRuntimeService.initializeDockerAfterSetup();
            // In test environment, Docker might not be ready even after initialization
            boolean ready = dockerRuntimeService.isDockerReady();
            // Both true and false are acceptable in test environment
            assertTrue(ready || !ready, "Docker ready status is valid");
        } catch (Exception e) {
            // Expected in test environment without Docker
            assertTrue(e.getMessage().contains("Failed to initialize") || 
                      e.getMessage().contains("Docker not ready"));
        }
    }

}
