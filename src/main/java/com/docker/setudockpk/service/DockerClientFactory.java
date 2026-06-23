package com.docker.setudockpk.service;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientBuilder;
import com.github.dockerjava.core.DockerClientConfig;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@Slf4j
public class DockerClientFactory {

    private static final String DEFAULT_DOCKER_HOST = "tcp://127.0.0.1:2375";
    private static final int CONNECTION_TIMEOUT_SECONDS = 30;
    private static final int RESPONSE_TIMEOUT_SECONDS = 45;

    /**
     * Creates a Docker client with Apache HTTP client transport
     * This ensures we avoid Jersey/JAX-RS dependency issues
     */
    public DockerClient createDockerClient() {
        return createDockerClient(DEFAULT_DOCKER_HOST);
    }

    /**
     * Creates a Docker client with Apache HTTP client transport for a specific host
     */
    public DockerClient createDockerClient(String dockerHost) {
        try {
            log.info(" Creating Docker client with Apache HTTP client transport...");
            
            // Create Docker client configuration
            DockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder()
                    .withDockerHost(dockerHost)
                    .withDockerTlsVerify(false)
                    .build();

            // Create Apache HTTP client with timeout
            DockerHttpClient httpClient = new ApacheDockerHttpClient.Builder()
                    .dockerHost(config.getDockerHost())
                    .connectionTimeout(Duration.ofSeconds(CONNECTION_TIMEOUT_SECONDS))
                    .responseTimeout(Duration.ofSeconds(RESPONSE_TIMEOUT_SECONDS))
                    .build();

            // Create Docker client with Apache HTTP client
            DockerClient dockerClient = DockerClientBuilder.getInstance(config)
                    .withDockerHttpClient(httpClient)
                    .build();

            log.info(" Docker client created successfully with Apache HTTP client transport");
            return dockerClient;
            
        } catch (Exception e) {
            log.error(" Failed to create Docker client: {}", e.getMessage());
            throw new RuntimeException("Failed to create Docker client", e);
        }
    }

    /**
     * Tests the Docker client connection
     */
    public boolean testConnection(DockerClient dockerClient) {
        try {
            dockerClient.pingCmd().exec();
            return true;
        } catch (Exception e) {
            log.warn(" Docker client connection test failed: {}", e.getMessage());
            return false;
        }
    }
}
