package com.docker.setudockpk;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientBuilder;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import org.junit.jupiter.api.Test;

import java.time.Duration;

public class DockerClientTest {

    @Test
    public void testDockerClientInitialization() {
        try {
            // Test the same configuration as used in the services
            DefaultDockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder()
                    .withDockerHost("tcp://127.0.0.1:2375")
                    .withDockerTlsVerify(false)
                    .build();

            // Create HTTP client with timeout
            ApacheDockerHttpClient httpClient = new ApacheDockerHttpClient.Builder()
                    .dockerHost(config.getDockerHost())
                    .connectionTimeout(Duration.ofSeconds(30))
                    .responseTimeout(Duration.ofSeconds(45))
                    .build();

            // Create Docker client
            DockerClient dockerClient = DockerClientBuilder.getInstance(config)
                    .withDockerHttpClient(httpClient)
                    .build();

            System.out.println("Docker client initialized successfully!");
            System.out.println("Client type: " + dockerClient.getClass().getName());
            
        } catch (Exception e) {
            System.err.println("Failed to initialize Docker client: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
